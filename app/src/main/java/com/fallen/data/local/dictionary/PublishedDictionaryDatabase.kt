package com.fallen.data.local.dictionary

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.fallen.core.errors.LearningException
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
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import com.fallen.core.network.offline

/** A release SQLite shipped with the app, in this class's schema. */
internal interface DictionaryBundle {
    /** SHA-256 of [open]'s bytes in lowercase hex, or null when this build ships no bundle. */
    fun hash(): String?
    fun open(): InputStream
}

/** The bundle debug builds package from `.local/offline/assets/dictionary` (see tools/OFFLINE.md). */
internal class AssetDictionaryBundle(context: Context) : DictionaryBundle {
    private val assets = context.applicationContext.assets
    override fun hash(): String? = try {
        assets.open("dictionary/published.sha256").bufferedReader().use { it.readText().trim() }
    } catch (_: IOException) { null }
    override fun open(): InputStream = assets.open("dictionary/published.sqlite")
}

internal class PublishedDictionaryDatabase(
    context: Context,
    private val name: String = "fallen-published-dictionary.db",
    private val includeSample: Boolean = false,
    /** Copied in before first use, so a fresh install needs no full download. */
    private val bundle: DictionaryBundle? = null,
) : PublishedDictionary, AutoCloseable {
    private val app = context.applicationContext
    override val offline get() = includeSample && app.offline()
    private val helper = Helper(context.applicationContext, name)
    private val syncLock = Mutex()
    // Runs once per instance: a failed copy is logged and the release is downloaded instead.
    private val bundleChecked by lazy {
        val source = bundle ?: return@lazy
        try {
            installBundle(source)
        } catch (error: Exception) {
            Log.w(TAG, "Bundled dictionary not installed; the release will be downloaded", error)
        }
    }

    /** [fresh] rebuilds slot 1 from an empty table because [base] is no longer served. */
    private data class Checkpoint(val base: String?, val target: String?, val cursor: String?, val fresh: Boolean = false)

    suspend fun update(fetch: suspend (String?, String?, String?) -> DictionaryChanges) = syncLock.withLock {
        var point = read { it.checkpoint() }
        val initialRelease = point.base
        while (true) {
            val page = try {
                fetch(if (point.fresh) null else point.base, point.target, point.cursor)
            } catch (error: LearningException) {
                if (error.code != "RELEASE_UNAVAILABLE") throw error
                point = when {
                    // The release being downloaded was withdrawn: restart towards the active one.
                    point.target != null -> restart(point.copy(target = null, cursor = null))
                    // The local release is gone from the server, so no diff can be computed from it.
                    // Keep serving it while a complete copy of the active release replaces it.
                    point.base != null && !point.fresh -> restart(point.copy(fresh = true))
                    else -> throw error
                }
                continue
            }
            check(point.target == null || point.target == page.releaseId)
            check(page.cursor == null || point.cursor == null || page.cursor > point.cursor!!)
            if (page.releaseId == point.base && !point.fresh) break
            point = apply(point, page)
            if (point.target == null) break
        }
        point.base != initialRelease
    }

    private suspend fun restart(point: Checkpoint) = read { db ->
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM lookup WHERE slot = 1")
            db.execSQL("DELETE FROM word WHERE slot = 1")
            db.saveCheckpoint(point)
            db.setTransactionSuccessful()
            point
        } finally { db.endTransaction() }
    }

    private fun installBundle(source: DictionaryBundle) {
        val expected = source.hash() ?: return
        val database = app.getDatabasePath(name)
        val marker = File(database.parentFile, "$name.bundle")
        if (database.isFile && marker.isFile && marker.readText() == expected) return
        database.parentFile?.mkdirs()
        val temporary = File(database.parentFile, "$name.bundle.tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(source.open(), digest).use { input ->
                temporary.outputStream().use { input.copyTo(it, 1 shl 16) }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == expected) { "Bundled dictionary checksum mismatch" }
            // The bundle replaces only the shared release cache; personal data lives in other databases.
            listOf("", "-wal", "-shm", "-journal").forEach { File(database.path + it).delete() }
            check(temporary.renameTo(database)) { "Could not install the bundled dictionary" }
            marker.writeText(expected)
        } finally { temporary.delete() }
    }

    override suspend fun hasCompleteRelease() = read { it.checkpoint().base !in sampleBases }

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
                db.execSQL("DELETE FROM lookup WHERE slot = 1")
                db.execSQL("DELETE FROM word WHERE slot = 1")
                if (!point.fresh) {
                    db.execSQL("INSERT INTO word SELECT 1, id, payload FROM word WHERE slot = 0")
                    db.execSQL("INSERT INTO lookup SELECT 1, kind, lookup, word_id FROM lookup WHERE slot = 0")
                }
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
            } else Checkpoint(point.base, page.releaseId, page.cursor, point.fresh)
            db.saveCheckpoint(next)
            db.setTransactionSuccessful()
            next
        } finally { db.endTransaction() }
    }

    private fun SQLiteDatabase.saveCheckpoint(point: Checkpoint) = replaceOrThrow("checkpoint", null, ContentValues().apply {
        put("id", 1)
        put("base", point.base)
        put("target", point.target)
        put("cursor", point.cursor)
        put("fresh", if (point.fresh) 1 else 0)
    })

    private fun SQLiteDatabase.checkpoint() = rawQuery("SELECT base, target, cursor, fresh FROM checkpoint WHERE id = 1", null).use {
        if (it.moveToFirst()) Checkpoint(it.getString(0), it.getString(1), it.getString(2), it.getInt(3) != 0)
        else Checkpoint(null, null, null)
    }

    private suspend fun <T> read(block: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        bundleChecked
        // Keep each query and its release pointer on the same SQLite snapshot.
        val db = helper.writableDatabase
        synchronized(helper) { block(db) }
    }

    private fun decode(value: String, release: String) = LocalLearningCodec.readWord(JSONObject(value)).copy(releaseId = release)

    /** fallEN's tools/dictionary/export-published-sqlite.ts writes this schema and version. */
    private class Helper(context: Context, name: String) : SQLiteOpenHelper(context, name, null, SCHEMA_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE word (slot INTEGER, id TEXT, payload TEXT NOT NULL, PRIMARY KEY(slot, id)) WITHOUT ROWID")
            db.execSQL("CREATE TABLE lookup (slot INTEGER, kind INTEGER, lookup TEXT COLLATE NOCASE, word_id TEXT, PRIMARY KEY(slot, kind, lookup, word_id)) WITHOUT ROWID")
            db.execSQL("CREATE INDEX lookup_word ON lookup(slot, word_id)")
            db.execSQL("CREATE TABLE checkpoint (id INTEGER PRIMARY KEY, base TEXT, target TEXT, cursor TEXT, fresh INTEGER NOT NULL DEFAULT 0)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            check(oldVersion == 1 && newVersion == 2) { "Unexpected dictionary schema upgrade" }
            db.execSQL("ALTER TABLE checkpoint ADD COLUMN fresh INTEGER NOT NULL DEFAULT 0")
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 2
        const val TAG = "fallEN"
        val sampleBases = setOf(null, "demo-authored-v1")
        val whitespace = Regex("\\s+")
        fun normalize(key: String) = Normalizer.normalize(key, Normalizer.Form.NFKC).trim().replace(whitespace, " ").lowercase(Locale.ROOT)
    }
}
