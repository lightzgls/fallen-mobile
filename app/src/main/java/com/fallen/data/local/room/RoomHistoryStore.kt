package com.fallen.data.local.room

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word

class RoomHistoryStore internal constructor(private val database: AppDatabase) : HistoryStore {
    constructor(context: Context) : this(AppDatabase.get(context))

    private val dao get() = database.history()
    private val queries get() = database.recentQueries()
    private val queryChanges = MutableStateFlow(0)
    val recentQueryRevision = queryChanges.asStateFlow()

    override suspend fun recentQueries(owner: String): List<String> =
        queries.list(owner, MAX_QUERIES).map(RecentQuery::text)

    override suspend fun recordQuery(owner: String, query: String) {
        val text = query.trim().lowercase(Locale.ROOT)
        if (owner.isBlank() || text.length !in 2..100) return
        val changed = database.withTransaction {
            val previous = queries.list(owner, MAX_QUERIES)
            val latest = previous.firstOrNull()
            val now = maxOf(System.currentTimeMillis(), (latest?.visitedAt ?: 0) + 1)
            // Coalesce results from the typing pause immediately before a longer query.
            latest?.takeIf { now - it.visitedAt < 5_000 && text.startsWith(it.text) && it.text != text }
                ?.let { queries.delete(owner, it.text) }
            queries.upsert(RecentQuery(owner, text, now))
            queries.trim(owner, MAX_QUERIES)
            queries.list(owner, MAX_QUERIES).map(RecentQuery::text) != previous.map(RecentQuery::text)
        }
        if (changed) queryChanges.update { it + 1 }
    }

    override suspend fun list(owner: String): List<Word> {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return emptyList()
        return dao.list(normalizedOwner).mapNotNull { entry -> runCatching { decodeWord(entry.wordJson) }.getOrNull() }
    }

    override suspend fun vocabularyLookupIds(owner: String): List<String> {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return emptyList()
        return dao.vocabularyCandidates(normalizedOwner).mapNotNull { entry ->
            val word = runCatching { JSONObject(entry.wordJson) }.getOrNull() ?: return@mapNotNull null
            entry.canonicalWordId.takeIf {
                word.optInt("version") > 0 && !word.isNull("releaseId") && word.optString("releaseId").isNotBlank()
            }
        }
    }

    override suspend fun record(owner: String, word: Word) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return
        val canonicalId = word.id.trim()
        if (canonicalId.isEmpty()) return
        database.withTransaction {
            val recordedAt = maxOf(System.currentTimeMillis(), dao.latestTimestamp(normalizedOwner) + 1)
            dao.upsert(HistoryEntry(normalizedOwner, canonicalId, encodeWord(word), recordedAt))
        }
    }

    override suspend fun clear(owner: String) {
        val normalizedOwner = owner.trim()
        if (normalizedOwner.isEmpty()) return
        dao.clear(normalizedOwner)
        if (queries.clear(normalizedOwner) > 0) queryChanges.update { it + 1 }
    }

    private companion object {
        const val MAX_QUERIES = 50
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
