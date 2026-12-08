package com.fallen.data.local.room

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word

class RoomHistoryStore(context: Context) : HistoryStore {
    private val database = Room.databaseBuilder(
        context.applicationContext,
        HistoryDatabase::class.java,
        "fallen-history.db",
    ).build()
    private val dao get() = database.historyDao()
    private val searches = context.getSharedPreferences("recent_dictionary_queries", Context.MODE_PRIVATE)
    private val searchLock = Any()
    private val queryChanges = MutableStateFlow(0)
    val recentQueryRevision = queryChanges.asStateFlow()

    private data class Query(val text: String, val visitedAt: Long)

    private fun queryRows(owner: String): List<Query> {
        val stored = runCatching { JSONArray(searches.getString(owner, "[]")) }.getOrNull() ?: return emptyList()
        return (0 until stored.length()).mapNotNull { index ->
            val row = stored.optJSONObject(index) ?: return@mapNotNull null
            val visitedAt = row.optLong("visitedAt")
            val text = row.optString("text")
            if (visitedAt > 0 && text.length in 2..100) Query(text, visitedAt) else null
        }
    }

    override suspend fun recentQueries(owner: String): List<String> = withContext(Dispatchers.IO) {
        synchronized(searchLock) { queryRows(owner).map(Query::text) }
    }

    override suspend fun recordQuery(owner: String, query: String): Unit = withContext(Dispatchers.IO) {
        val text = query.trim().lowercase(Locale.ROOT)
        if (owner.isBlank() || text.length !in 2..100) return@withContext
        synchronized(searchLock) {
            val now = System.currentTimeMillis()
            val previous = queryRows(owner)
            val latest = previous.firstOrNull()
            // Coalesce results from the typing pause immediately before a longer query.
            val extended = latest?.takeIf { now - it.visitedAt < 5_000 && text.startsWith(it.text) }
            val rows = (listOf(Query(text, now)) + previous.filterNot {
                it == extended
            }).take(50)
            val json = JSONArray(rows.map { JSONObject().put("text", it.text).put("visitedAt", it.visitedAt) })
            searches.edit().putString(owner, json.toString()).apply()
            if (rows.map(Query::text) != previous.map(Query::text)) queryChanges.update { it + 1 }
        }
    }

    override suspend fun list(owner: String): List<Word> = withContext(Dispatchers.IO) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return@withContext emptyList()
        dao.list(normalizedOwner).mapNotNull { entry -> runCatching { decodeWord(entry.wordJson) }.getOrNull() }
    }

    override suspend fun vocabularyLookupIds(owner: String): List<String> = withContext(Dispatchers.IO) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return@withContext emptyList()
        dao.listVocabularyCandidates(normalizedOwner).use { entries ->
            buildList {
                while (entries.moveToNext()) {
                    val word = runCatching { JSONObject(entries.getString(1)) }.getOrNull() ?: continue
                    if (word.optInt("version") > 0 && !word.isNull("releaseId") && word.optString("releaseId").isNotBlank()) {
                        add(entries.getString(0))
                    }
                }
            }
        }
    }

    override suspend fun record(owner: String, word: Word) = withContext(Dispatchers.IO) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return@withContext
        val canonicalId = word.id.trim()
        if (canonicalId.isEmpty()) return@withContext
        database.runInTransaction {
            val recordedAt = maxOf(System.currentTimeMillis(), dao.latestTimestamp(normalizedOwner) + 1)
            dao.upsert(HistoryEntry(normalizedOwner, canonicalId, encodeWord(word), recordedAt))
        }
    }

    override suspend fun clear(owner: String) = withContext(Dispatchers.IO) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isNotEmpty()) {
            dao.clear(normalizedOwner)
            synchronized(searchLock) {
                if (searches.contains(normalizedOwner)) {
                    searches.edit().remove(normalizedOwner).apply()
                    queryChanges.update { it + 1 }
                }
            }
        }
    }

    private fun encodeWord(word: Word): String = JSONObject().apply {
        put("id", word.id)
        put("version", word.version)
        put("spelling", word.spelling)
        put("phonetic", word.phonetic)
        put("meanings", JSONArray().apply {
            word.meanings.forEach { meaning -> put(JSONObject().apply {
                put("id", meaning.id)
                put("partOfSpeech", meaning.partOfSpeech)
                put("text", meaning.text)
                put("example", meaning.example)
                put("translation", meaning.translation)
                meaning.image?.let { put("image", it) }
            }) }
        })
        word.releaseId?.let { put("releaseId", it) }
        word.image?.let { put("image", it) }
        put("speechText", word.speechText)
    }.toString()

    private fun decodeWord(json: String): Word {
        val value = JSONObject(json)
        val meaningsJson = value.optJSONArray("meanings") ?: JSONArray()
        val meanings = (0 until meaningsJson.length()).map { index ->
            val item = meaningsJson.getJSONObject(index)
            Meaning(
                id = item.optString("id"),
                partOfSpeech = item.optString("partOfSpeech"),
                text = item.optString("text"),
                example = item.optString("example"),
                translation = item.optString("translation"),
                image = item.optString("image").takeIf { it.isNotEmpty() },
            )
        }
        return Word(
            id = value.getString("id"),
            version = value.optInt("version"),
            spelling = value.getString("spelling"),
            phonetic = value.optString("phonetic"),
            meanings = meanings,
            releaseId = value.optString("releaseId").takeIf { it.isNotEmpty() },
            image = value.optString("image").takeIf { it.isNotEmpty() },
            speechText = value.optString("speechText").ifEmpty { value.getString("spelling") },
        )
    }
}
