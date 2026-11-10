package com.fallen.data.local.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalDictionaryReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Locale

internal class KalaDictionary(private val context: Context) : LocalDictionaryReader {
    private val database by lazy {
        val destination = File(context.noBackupFilesDir, FILE_NAME)
        if (!destination.isFile) {
            val temporary = File.createTempFile("kala-", ".tmp", destination.parentFile)
            try {
                context.assets.open("dictionary/$FILE_NAME").use { source ->
                    temporary.outputStream().use { source.copyTo(it) }
                }
                check(temporary.renameTo(destination)) { "Không thể cài đặt từ điển KALA." }
            } finally {
                temporary.delete()
            }
        }
        SQLiteDatabase.openDatabase(destination.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> =
        withContext(Dispatchers.IO) {
            val key = normalize(query)
            if (key.isEmpty() || limit <= 0) return@withContext emptyList()
            val prefix = key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            val matches = DictionaryDirection.entries.flatMap { direction ->
                val exact = readEntry(direction, key, detail = false)
                val rows = database.rawQuery(
                    """SELECT word, ${direction.phoneticColumn}, mean FROM ${direction.table}
                       WHERE word LIKE ? ESCAPE '\' AND word <> ? ORDER BY word LIMIT ?""",
                    arrayOf(prefix, key, limit.toString()),
                ).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            add(summary(direction, cursor.getString(0), cursor.getString(1), cursor.getString(2)))
                        }
                    }
                }
                listOfNotNull(exact) + rows
            }
            matches.sortedWith(compareBy({ normalize(it.headword) != key }, { it.direction }, { it.headword }))
                .take(limit)
        }

    override suspend fun entry(direction: DictionaryDirection, headword: String): LocalDictionaryEntry? =
        withContext(Dispatchers.IO) {
            val original = readEntry(direction, normalize(headword), detail = true) ?: return@withContext null
            var result = original
            val visited = mutableSetOf(result.headword)
            while (result.entryHtml.isBlank() && result.shortMeaning.startsWith("@")) {
                val target = normalize(result.shortMeaning.removePrefix("@"))
                val next = readEntry(direction, target, detail = true) ?: return@withContext original
                if (!visited.add(next.headword)) return@withContext original
                result = next
            }
            result
        }

    private fun readEntry(direction: DictionaryDirection, key: String, detail: Boolean): LocalDictionaryEntry? {
        val fields = if (detail) ", entry_html, entry_text" else ""
        return database.rawQuery(
            "SELECT word, ${direction.phoneticColumn}, mean$fields FROM ${direction.table} WHERE word = ?",
            arrayOf(key),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val result = summary(direction, cursor.getString(0), cursor.getString(1), cursor.getString(2))
            if (detail) result.copy(
                entryHtml = cursor.getString(3).orEmpty(),
                entryText = cursor.getString(4).orEmpty(),
            ) else result
        }
    }

    private fun summary(direction: DictionaryDirection, headword: String, phonetic: String?, meaning: String?) =
        LocalDictionaryEntry(
            direction, headword, phonetic.orEmpty().substringBefore("#;#").trim(),
            meaning.orEmpty().trim().trimEnd('#'),
        )

    private val DictionaryDirection.table: String
        get() = if (this == DictionaryDirection.ENGLISH_VIETNAMESE) "av" else "va"

    private val DictionaryDirection.phoneticColumn: String
        get() = if (this == DictionaryDirection.ENGLISH_VIETNAMESE) "pro" else "NULL"

    private fun normalize(value: String) = Normalizer.normalize(value.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

    private companion object {
        const val FILE_NAME = "kala-9.5.2.sqlite"
    }
}
