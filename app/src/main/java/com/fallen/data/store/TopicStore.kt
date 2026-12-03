package com.fallen.data.store

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class LearningTopic(val id: String, val title: String)
internal data class TopicLesson(val releaseId: String, val level: String, val words: List<Word>)

internal class TopicStore(
    context: Context,
    private val callable: LearningCallable,
    owner: String,
    private val local: SQLiteLocalLearningStore,
) {
    private val syncLock = Mutex()
    private val cache = context.getSharedPreferences("learning_topics", Context.MODE_PRIVATE)
    private val prefix = "$owner:"

    suspend fun syncStudy() = syncLock.withLock {
        for (event in local.pendingTopicStudy()) {
            try {
                callable.call("recordTopicStudy", mapOf(
                    "commandId" to event.commandId,
                    "topicId" to event.topicId,
                    "releaseId" to event.releaseId,
                    "attempts" to listOf(mapOf(
                        "meaningId" to event.meaningId,
                        "outcome" to "LEARNED",
                        "occurredAt" to event.occurredAt,
                    )),
                ))
            } catch (error: LearningException) {
                // The active catalog cannot accept results for a retired release.
                if (error.code != "RELEASE_UNAVAILABLE") throw error
            }
            local.acknowledgeTopicStudy(event.commandId)
        }
    }

    suspend fun cachedTopics(): List<LearningTopic>? = withContext(Dispatchers.IO) {
        cache.getString(prefix + "catalog", null)?.let { saved ->
            runCatching {
                val items = JSONArray(saved)
                List(items.length()) { index ->
                    val row = items.getJSONObject(index)
                    LearningTopic(row.getString("id"), row.getString("title"))
                }
            }.getOrNull()
        }
    }

    suspend fun topics(interests: List<String>, signedIn: Boolean): List<LearningTopic> {
        val input = mapOf("interestTopicIds" to interests, "useLearningProgress" to signedIn)
        val items = (callable.call("getLearningTopics", input)["items"] as? List<*>)
            ?: throw LearningException("INVALID_RESPONSE")
        val topics = items.map { item ->
            val row = item.asMap()
            LearningTopic(row.requiredText("id"), row.requiredText("title"))
        }
        withContext(Dispatchers.IO) {
            val saved = JSONArray()
            topics.forEach { saved.put(JSONObject().put("id", it.id).put("title", it.title)) }
            cache.edit().putString(prefix + "catalog", saved.toString()).apply()
        }
        return topics
    }

    suspend fun cachedLesson(topicId: String): TopicLesson? = withContext(Dispatchers.IO) {
        cache.getString(prefix + "lesson:" + topicId, null)?.let { saved ->
            runCatching {
                val row = JSONObject(saved)
                val words = row.getJSONArray("words")
                TopicLesson(row.getString("release"), row.getString("level"),
                    List(words.length()) { LocalLearningCodec.readWord(words.getJSONObject(it)) })
            }.getOrNull()
        }
    }

    suspend fun lesson(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
        excludeMeaningIds: Set<String> = emptySet(),
    ): TopicLesson {
        if (signedIn) syncStudy()
        val response = callable.call("getLearningTopicRecommendations", buildMap {
            put("topicId", topicId)
            if (level != null) put("cefrLevel", level)
            put("interestTopicIds", interests)
            put("useLearningProgress", signedIn)
            if (excludeMeaningIds.isNotEmpty()) put("excludeMeaningIds", excludeMeaningIds.toList())
        })
        val release = response.requiredText("releaseId")
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        val words = items.map { item ->
            val row = item.asMap()
            val meaning = row["meaning"].asMap()
            if (meaning.requiredText("id") != row.requiredText("meaningId")) throw LearningException("INVALID_RESPONSE")
            LearningResponseMapper.word(row + mapOf("releaseId" to release, "meanings" to listOf(meaning)))
        }
        val effectiveLevel = response["effectiveCefrLevel"] as? String ?: response.requiredText("cefrLevel")
        if (excludeMeaningIds.isEmpty()) withContext(Dispatchers.IO) {
            val saved = JSONObject().put("release", release).put("level", effectiveLevel)
                .put("words", JSONArray().apply { words.forEach { put(LocalLearningCodec.word(it)) } })
            cache.edit().putString(prefix + "lesson:" + topicId, saved.toString()).apply()
        }
        return TopicLesson(release, effectiveLevel, words)
    }

    private fun Map<String, Any?>.requiredText(key: String): String =
        (get(key) as? String)?.takeIf(String::isNotBlank) ?: throw LearningException("INVALID_RESPONSE")
}
