package com.fallen.data.local.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.Word
import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.data.local.learning.OfflineTopicPack
import com.fallen.domain.model.TopicLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

internal fun Context.offline(): Boolean {
    val network = getSystemService(ConnectivityManager::class.java) ?: return false
    return network.getNetworkCapabilities(network.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
}

internal class OfflineKala private constructor(private val db: SQLiteDatabase) {
    val release = db.rawQuery("SELECT base FROM checkpoint", null).use {
        check(it.moveToFirst())
        it.getString(0)
    }

    fun decode(payload: String): Word =
        LocalLearningCodec.readWord(JSONObject(payload)).copy(releaseId = release)

    fun search(key: String): List<Word> {
        if (key.isBlank()) return emptyList()
        val prefix = key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return db.rawQuery(
            """SELECT payload FROM (SELECT word_id, min(lookup) AS k FROM lookup
               WHERE lookup LIKE ? ESCAPE '\' GROUP BY word_id ORDER BY k = ? DESC, k LIMIT 20)
               JOIN word ON word.id = word_id ORDER BY k = ? DESC, k""",
            arrayOf(prefix, key, key),
        ).use { rows -> buildList { while (rows.moveToNext()) add(decode(rows.getString(0))) } }
    }

    fun word(id: String) = db.rawQuery("SELECT payload FROM word WHERE id=?", arrayOf(id)).use {
        if (it.moveToFirst()) decode(it.getString(0)) else null
    }

    fun topics() = db.rawQuery("SELECT id,title FROM topic ORDER BY rowid", null).use { rows ->
        buildList { while (rows.moveToNext()) add(rows.getString(0) to rows.getString(1)) }
    }

    fun pack(topic: String, queries: List<String>, excluded: Set<String>): OfflineTopicPack {
        val candidates = linkedMapOf<String, OfflineTopicCandidate>()
        fun collect(filter: String, args: Array<String>, count: Int) {
            db.rawQuery(
                """SELECT s.id,s.level,s.review,s.word FROM sense s
                   WHERE s.topic=? AND $filter ORDER BY s.review, s.example DESC, s.rowid""",
                arrayOf(topic, *args),
            ).use { rows ->
                val target = candidates.size + count
                while (candidates.size < target && rows.moveToNext()) {
                    val id = rows.getString(0)
                    if (id in excluded || id in candidates) continue
                    val level = TopicLevel.parse(rows.getString(1)) ?: continue
                    val word = word(rows.getString(3)) ?: continue
                    val sense = word.meanings.find { it.id == id } ?: continue
                    candidates[id] = OfflineTopicCandidate(
                        word.copy(meanings = listOf(sense)),
                        mapOf(topic to if (rows.getInt(2) == 0) 1.0 else 0.94),
                        level,
                    )
                }
            }
        }
        val keys = queries.take(12).map { it.trim().lowercase() }.distinct().toTypedArray()
        if (keys.isNotEmpty()) {
            val params = keys.joinToString { "?" }
            collect("s.word IN (SELECT word_id FROM lookup WHERE lookup IN ($params))", keys, 48)
        }
        TopicLevel.entries.forEach { collect("s.level=?", arrayOf(it.name), 40) }
        return OfflineTopicPack(release, System.currentTimeMillis(), candidates.values.toList(), includesHarder = true)
    }

    fun addChallenges(pool: JSONArray, misses: JSONArray) {
        fun add(id: String, target: String? = null) {
            val source = sense(id) ?: return
            val row = JSONObject().put("word", LocalLearningCodec.word(source))
            if (target != null) {
                val other = sense(target) ?: return
                row.put("target", JSONObject().put("wordId", other.id).put("senseId", target))
            }
            pool.put(row)
        }
        for (i in 0 until misses.length()) {
            val id = misses.getJSONObject(i).getString("senseId")
            val other = db.rawQuery("SELECT other FROM synonym WHERE id=? LIMIT 1", arrayOf(id)).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            add(id, other)
            if (other != null) add(other, id)
        }
        db.rawQuery("SELECT id,other FROM synonym ORDER BY random() LIMIT 5", null).use {
            while (it.moveToNext()) {
                add(it.getString(0), it.getString(1))
                add(it.getString(1), it.getString(0))
            }
        }
        db.rawQuery("SELECT id FROM sense WHERE example=1 AND level IN ('A1','A2') ORDER BY random() LIMIT 10", null).use {
            while (it.moveToNext()) add(it.getString(0))
        }
    }

    private fun sense(id: String): Word? {
        val key = db.rawQuery("SELECT word FROM sense WHERE id=? LIMIT 1", arrayOf(id)).use {
            if (!it.moveToFirst()) return null
            it.getString(0)
        }
        val word = word(key) ?: return null
        return word.copy(meanings = listOf(word.meanings.first { it.id == id }))
    }

    companion object {
        private var instance: OfflineKala? = null

        suspend fun open(context: Context) = withContext(Dispatchers.IO) {
            synchronized(this@Companion) {
                instance ?: install(context)?.also { instance = it }
            }
        }

        private fun install(context: Context): OfflineKala? {
            if ("kala.sha256" !in context.assets.list("").orEmpty()) return null
            val hash = context.assets.open("kala.sha256").bufferedReader().use { it.readText().trim() }
            val file = File(context.noBackupFilesDir, "kala-$hash.db")
            if (!file.exists()) {
                val temp = File(file.parentFile, "kala.tmp")
                val digest = MessageDigest.getInstance("SHA-256")
                DigestInputStream(GZIPInputStream(context.assets.open("kala.pack")), digest).use { input ->
                    temp.outputStream().use { input.copyTo(it, 65536) }
                }
                check(digest.digest().joinToString("") { "%02x".format(it) } == hash)
                check(temp.renameTo(file))
            }
            return OfflineKala(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY))
        }
    }
}
