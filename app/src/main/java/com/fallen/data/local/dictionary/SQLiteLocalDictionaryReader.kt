package com.fallen.data.local.dictionary

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalDictionaryReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Locale

/** Read-only adapter for the KALA `av` (English→Vietnamese) and `va` (Vietnamese→English) tables. */
class SQLiteLocalDictionaryReader private constructor(
    private val database: SQLiteDatabase,
) : LocalDictionaryReader, AutoCloseable {
    override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> =
        withContext(Dispatchers.IO) {
            val normalized = query.trim().lowercase(Locale.ROOT)
            if (normalized.isEmpty() || limit <= 0) return@withContext emptyList()
            val resultLimit = limit.coerceAtMost(MAX_RESULTS)
            val results = ArrayList<LocalDictionaryEntry>(resultLimit)
            val seen = mutableSetOf<String>()

            for (table in TABLES) {
                if (results.size == resultLimit) break
                appendUnique(
                    results,
                    seen,
                    find(table, "word = ? COLLATE NOCASE", arrayOf(normalized), resultLimit, includeDetails = false),
                    resultLimit,
                )
            }

            val unaccented = removeDiacritics(normalized)
            val vietnameseTable = TABLES[1]
            if (results.size < resultLimit) {
                appendUnique(
                    results,
                    seen,
                    find(
                        vietnameseTable,
                        "word_ko_dau = ? COLLATE NOCASE",
                        arrayOf(unaccented),
                        resultLimit,
                        includeDetails = false,
                    ),
                    resultLimit,
                )
            }

            val prefixPattern = escapeLike(normalized) + "%"
            for (table in TABLES) {
                if (results.size == resultLimit) break
                appendUnique(
                    results,
                    seen,
                    find(
                        table,
                        "word LIKE ? ESCAPE '\\' COLLATE NOCASE AND word <> ? COLLATE NOCASE",
                        arrayOf(prefixPattern, normalized),
                        resultLimit,
                        includeDetails = false,
                    ),
                    resultLimit,
                )
            }

            if (results.size < resultLimit) {
                appendUnique(
                    results,
                    seen,
                    find(
                        vietnameseTable,
                        "word_ko_dau LIKE ? ESCAPE '\\' COLLATE NOCASE",
                        arrayOf(escapeLike(unaccented) + "%"),
                        resultLimit,
                        includeDetails = false,
                    ),
                    resultLimit,
                )
            }
            results
        }

    override suspend fun entry(
        direction: DictionaryDirection,
        headword: String,
    ): LocalDictionaryEntry? = withContext(Dispatchers.IO) {
        val key = headword.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) return@withContext null
        find(
            tableFor(direction),
            "word = ? COLLATE NOCASE",
            arrayOf(key),
            1,
            includeDetails = true,
        ).firstOrNull()
    }

    override fun close() = database.close()

    private fun find(
        table: DictionaryTable,
        selection: String,
        selectionArgs: Array<String>,
        limit: Int,
        includeDetails: Boolean,
    ): List<LocalDictionaryEntry> {
        if (limit <= 0) return emptyList()
        val results = ArrayList<LocalDictionaryEntry>(limit)
        database.query(
            table.name,
            table.columns(includeDetails),
            selection,
            selectionArgs,
            null,
            null,
            "word COLLATE NOCASE",
            limit.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) results += cursor.toEntry(table.direction)
        }
        return results
    }

    private fun Cursor.toEntry(direction: DictionaryDirection) = LocalDictionaryEntry(
        direction = direction,
        headword = getString(getColumnIndexOrThrow("word")).orEmpty(),
        phonetic = getString(getColumnIndexOrThrow("phonetic")).orEmpty(),
        shortMeaning = getString(getColumnIndexOrThrow("mean")).orEmpty(),
        entryHtml = getString(getColumnIndexOrThrow("entry_html")).orEmpty(),
        entryText = getString(getColumnIndexOrThrow("entry_text")).orEmpty(),
    )

    companion object {
        private const val MAX_RESULTS = 100
        private val TABLES = listOf(
            DictionaryTable(
                name = "av",
                direction = DictionaryDirection.ENGLISH_VIETNAMESE,
                phoneticColumn = "pro",
                expectedColumns = setOf("word", "pro", "mean", "entry_html", "entry_text"),
            ),
            DictionaryTable(
                name = "va",
                direction = DictionaryDirection.VIETNAMESE_ENGLISH,
                phoneticColumn = "''",
                expectedColumns = setOf("word", "word_ko_dau", "mean", "entry_html", "entry_text"),
            ),
        )

        /** Returns null when this build does not contain the optional local dictionary asset. */
        fun open(context: Context): SQLiteLocalDictionaryReader? =
            LocalDictionaryAsset.materialize(context)?.let { open(it) }

        internal fun open(databaseFile: File): SQLiteLocalDictionaryReader {
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            try {
                validateSchema(database)
                return SQLiteLocalDictionaryReader(database)
            } catch (failure: Throwable) {
                database.close()
                throw failure
            }
        }

        private fun validateSchema(database: SQLiteDatabase) {
            for (table in TABLES) {
                val columns = database.rawQuery(
                    "PRAGMA table_info(${table.name})",
                    null,
                ).use { cursor ->
                    buildSet {
                        val nameColumn = cursor.getColumnIndexOrThrow("name")
                        while (cursor.moveToNext()) add(cursor.getString(nameColumn))
                    }
                }
                require(columns.containsAll(table.expectedColumns)) {
                    "Local dictionary table ${table.name} is missing expected KALA columns"
                }
            }
        }

        private fun tableFor(direction: DictionaryDirection) = when (direction) {
            DictionaryDirection.ENGLISH_VIETNAMESE -> TABLES[0]
            DictionaryDirection.VIETNAMESE_ENGLISH -> TABLES[1]
        }

        private fun appendUnique(
            destination: MutableList<LocalDictionaryEntry>,
            seen: MutableSet<String>,
            candidates: List<LocalDictionaryEntry>,
            limit: Int,
        ) {
            if (destination.size >= limit) return
            for (candidate in candidates) {
                val key = "${candidate.direction.name}:${candidate.headword.lowercase(Locale.ROOT)}"
                if (seen.add(key)) destination += candidate
                if (destination.size >= limit) return
            }
        }

        private fun removeDiacritics(value: String): String = Normalizer
            .normalize(value, Normalizer.Form.NFD)
            .filterNot { character -> Character.getType(character) == Character.NON_SPACING_MARK.toInt() }
            .replace('đ', 'd')
            .replace('Đ', 'd')

        private fun escapeLike(value: String): String = buildString(value.length) {
            value.forEach { character ->
                if (character == '%' || character == '_' || character == '\\') append('\\')
                append(character)
            }
        }
    }
}

private data class DictionaryTable(
    val name: String,
    val direction: DictionaryDirection,
    val phoneticColumn: String,
    val expectedColumns: Set<String>,
) {
    fun columns(includeDetails: Boolean) = if (includeDetails) {
        arrayOf("word", "$phoneticColumn AS phonetic", "mean", "entry_html", "entry_text")
    } else {
        arrayOf("word", "$phoneticColumn AS phonetic", "mean", "'' AS entry_html", "'' AS entry_text")
    }
}
