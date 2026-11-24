package com.fallen.data.local.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.fallen.BuildConfig
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalDictionaryReader
import java.io.File
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Read formatted entries on demand; the complete dictionary never enters the Java heap. */
internal class FormattedKalaDictionary(private val context: Context) : LocalDictionaryReader {
    private val database by lazy {
        val destination = File(context.noBackupFilesDir, "kala-formatted-${BuildConfig.DICTIONARY_DATABASE_ID}.sqlite")
        if (!destination.isFile) {
            val temporary = File.createTempFile("kala-formatted-", ".tmp", context.noBackupFilesDir)
            try {
                context.assets.open("dictionary/preview.sqlite").use { input ->
                    temporary.outputStream().use { input.copyTo(it) }
                }
                check(temporary.renameTo(destination)) { "Không thể cài đặt từ điển đã chuyển đổi." }
            } finally { temporary.delete() }
        }
        SQLiteDatabase.openDatabase(destination.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> = withContext(Dispatchers.IO) {
        val key = normalize(query)
        if (key.isEmpty() || limit <= 0) return@withContext emptyList()
        val prefix = key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        database.rawQuery("""SELECT e.direction,e.headword,e.phonetic,e.short_mean,e.payload FROM
            (SELECT direction,entry_id,MIN(CASE WHEN lookup=? THEN 0 ELSE 1 END) AS rank,MIN(lookup) AS sort_key
             FROM lookup WHERE lookup LIKE ? ESCAPE '\' GROUP BY direction,entry_id
             ORDER BY rank,sort_key,direction LIMIT ?) k
            JOIN entry e ON e.direction=k.direction AND e.id=k.entry_id ORDER BY k.rank,k.sort_key,e.direction""",
            arrayOf(key, prefix, limit.coerceAtMost(50).toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(LocalDictionaryEntry(direction(cursor.getString(0)),
                    cursor.getString(1), cursor.getString(2), cursor.getString(3),
                    formattedWord = LocalLearningCodec.readWord(JSONObject(cursor.getString(4)))))
            }
        }
    }

    override suspend fun entry(direction: DictionaryDirection, headword: String): LocalDictionaryEntry? = withContext(Dispatchers.IO) {
        database.rawQuery("""SELECT e.payload FROM lookup k JOIN entry e ON e.direction=k.direction AND e.id=k.entry_id
            WHERE k.direction=? AND k.lookup=? LIMIT 1""", arrayOf(if (direction == DictionaryDirection.ENGLISH_VIETNAMESE) "av" else "va", normalize(headword))).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val word = LocalLearningCodec.readWord(JSONObject(cursor.getString(0)))
            LocalDictionaryEntry(direction, word.spelling, word.phonetic, word.meanings.firstOrNull()?.text.orEmpty(), formattedWord = word)
        }
    }

    private fun direction(value: String) = if (value == "av") DictionaryDirection.ENGLISH_VIETNAMESE else DictionaryDirection.VIETNAMESE_ENGLISH
    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
}
