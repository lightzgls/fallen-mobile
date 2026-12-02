package com.fallen.data.local.room

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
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
        if (normalizedOwner.isNotEmpty()) dao.clear(normalizedOwner)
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
