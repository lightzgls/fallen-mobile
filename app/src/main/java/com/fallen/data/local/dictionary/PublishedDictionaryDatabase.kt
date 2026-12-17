package com.fallen.data.local.dictionary

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryChanges
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.PublishedDictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

internal class PublishedDictionaryDatabase(
    context: Context,
    name: String = "fallen-published-dictionary.db",
    private val includeSample: Boolean = false,
) : PublishedDictionary, AutoCloseable {
    private val app = context.applicationContext
    val offline get() = includeSample && app.offline()
    private val helper = Helper(context.applicationContext, name)
    private val syncLock = Mutex()

    private data class Checkpoint(val base: String?, val target: String?, val cursor: String?)

    suspend fun update(fetch: suspend (String?, String?, String?) -> DictionaryChanges) = syncLock.withLock {
        var point = read { it.checkpoint() }
        val initialRelease = point.base
        do {
            val page = fetch(point.base, point.target, point.cursor)
            check(point.target == null || point.target == page.releaseId)
            check(page.cursor == null || point.cursor == null || page.cursor > point.cursor!!)
            if (page.releaseId == point.base) break
            point = apply(point, page)
        } while (point.target != null)
        point.base != initialRelease
    }

    override suspend fun hasRelease() = includeSample || read { it.checkpoint().base != null }

    override fun close() = helper.close()

    override suspend fun search(query: String): List<Word> = withContext(Dispatchers.IO) {
        if (offline) OfflineKala.open(app)?.let { return@withContext it.search(normalize(query)) }
        read { db ->
            val key = normalize(query)
            val release = db.checkpoint().base
            if (includeSample && release in sampleBases) {
                if (key.isEmpty()) return@read emptyList()
                return@read SampleDictionary.words.mapNotNull { word ->
                    val lookup = (listOf(word.spelling) + SampleDictionary.aliases[word.id].orEmpty()).map(::normalize)
                    when {
                        key in lookup -> 0 to word
                        lookup.any { it.startsWith(key) } -> 1 to word
                        else -> null
                    }
                }.sortedWith(compareBy({ it.first }, { it.second.spelling })).take(20).map { it.second }
            }
            if (key.isEmpty() || release == null) return@read emptyList()
            val pattern = key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            db.rawQuery(
                """SELECT w.payload FROM (SELECT word_id, MIN(CASE WHEN lookup = ? THEN 0 ELSE 1 END) AS rank,
                    MIN(lookup) AS sort_key FROM lookup WHERE slot = 0 AND kind = 0 AND lookup LIKE ? ESCAPE '\'
                    GROUP BY word_id ORDER BY rank, sort_key LIMIT 20) k
                    JOIN word w ON w.slot = 0 AND w.id = k.word_id ORDER BY k.rank, k.sort_key""",
                arrayOf(key, pattern),
            ).use { rows -> buildList { while (rows.moveToNext()) add(decode(rows.getString(0), release)) } }
        }
    }

    override suspend fun word(id: String): Word? = withContext(Dispatchers.IO) {
        if (offline) OfflineKala.open(app)?.let { return@withContext it.word(id) }
        read { db ->
            val release = db.checkpoint().base
            if (includeSample && release in sampleBases) return@read SampleDictionary.byId[id]
            if (release == null) return@read null
            db.rawQuery("SELECT payload FROM word WHERE slot = 0 AND id = ?", arrayOf(id)).use { rows ->
                if (rows.moveToFirst()) decode(rows.getString(0), release) else null
            }
        }
    }

    override suspend fun resolveLegacy(entry: LocalDictionaryEntry): Word? = read { db ->
        if (entry.direction != DictionaryDirection.ENGLISH_VIETNAMESE) return@read null
        val release = db.checkpoint().base ?: return@read null
        db.rawQuery(
            """SELECT w.payload FROM lookup k JOIN word w ON w.slot = k.slot AND w.id = k.word_id
                WHERE k.slot = 0 AND k.kind = 1 AND k.lookup = ? LIMIT 2""",
            arrayOf(normalize("av:${entry.headword}")),
        ).use { rows ->
            if (!rows.moveToFirst()) return@use null
            val result = decode(rows.getString(0), release)
            if (rows.moveToNext()) null else result
        }
    }

    private suspend fun apply(point: Checkpoint, page: DictionaryChanges) = read { db ->
        db.beginTransaction()
        try {
            if (point.target == null) {
                db.execSQL("INSERT INTO word SELECT 1, id, payload FROM word WHERE slot = 0")
                db.execSQL("INSERT INTO lookup SELECT 1, kind, lookup, word_id FROM lookup WHERE slot = 0")
            }
            page.items.forEach { change ->
                db.delete("lookup", "slot = 1 AND word_id = ?", arrayOf(change.id))
                db.delete("word", "slot = 1 AND id = ?", arrayOf(change.id))
                change.word?.let { word ->
                    db.insertOrThrow("word", null, ContentValues().apply {
                        put("slot", 1)
                        put("id", word.id)
                        put("payload", LocalLearningCodec.word(word).toString())
                    })
                    fun addKeys(kind: Int, keys: List<String>) {
                        keys.map(::normalize).filter(String::isNotEmpty).distinct().forEach { key ->
                            db.insertOrThrow("lookup", null, ContentValues().apply {
                                put("slot", 1)
                                put("kind", kind)
                                put("lookup", key)
                                put("word_id", word.id)
                            })
                        }
                    }
                    addKeys(0, listOf(word.spelling) + change.aliases)
                    addKeys(1, change.sourceKeys)
                }
            }
            val next = if (page.cursor == null) {
                db.execSQL("DELETE FROM lookup WHERE slot = 0")
                db.execSQL("DELETE FROM word WHERE slot = 0")
                db.execSQL("UPDATE word SET slot = 0 WHERE slot = 1")
                db.execSQL("UPDATE lookup SET slot = 0 WHERE slot = 1")
                Checkpoint(page.releaseId, null, null)
            } else Checkpoint(point.base, page.releaseId, page.cursor)
            db.replaceOrThrow("checkpoint", null, ContentValues().apply {
                put("id", 1)
                put("base", next.base)
                put("target", next.target)
                put("cursor", next.cursor)
            })
            db.setTransactionSuccessful()
            next
        } finally { db.endTransaction() }
    }

    private fun SQLiteDatabase.checkpoint() = rawQuery("SELECT base, target, cursor FROM checkpoint WHERE id = 1", null).use {
        if (it.moveToFirst()) Checkpoint(it.getString(0), it.getString(1), it.getString(2)) else Checkpoint(null, null, null)
    }

    private suspend fun <T> read(block: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        // Keep each query and its release pointer on the same SQLite snapshot.
        val db = helper.writableDatabase
        synchronized(helper) { block(db) }
    }

    private fun decode(value: String, release: String) = LocalLearningCodec.readWord(JSONObject(value)).copy(releaseId = release)

    private class Helper(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE word (slot INTEGER, id TEXT, payload TEXT NOT NULL, PRIMARY KEY(slot, id)) WITHOUT ROWID")
            db.execSQL("CREATE TABLE lookup (slot INTEGER, kind INTEGER, lookup TEXT COLLATE NOCASE, word_id TEXT, PRIMARY KEY(slot, kind, lookup, word_id)) WITHOUT ROWID")
            db.execSQL("CREATE INDEX lookup_word ON lookup(slot, word_id)")
            db.execSQL("CREATE TABLE checkpoint (id INTEGER PRIMARY KEY, base TEXT, target TEXT, cursor TEXT)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unexpected dictionary schema upgrade")
    }

    private companion object {
        val sampleBases = setOf(null, "demo-authored-v1")
        val whitespace = Regex("\\s+")
        fun normalize(key: String) = Normalizer.normalize(key, Normalizer.Form.NFKC).trim().replace(whitespace, " ").lowercase(Locale.ROOT)
    }
}
