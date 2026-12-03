package com.fallen.data.local

import android.content.Context
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import com.fallen.domain.port.TopicStudyOutbox
import org.json.JSONArray
import org.json.JSONObject

internal class LocalTopicStudyOutbox(context: Context) : TopicStudyOutbox {
    private val prefs = context.getSharedPreferences("topic_study_outbox", Context.MODE_PRIVATE)

    override fun enqueue(owner: String, batch: PendingTopicStudyBatch) {
        val existing = pending(owner)
        if (existing.any { it.commandId == batch.commandId }) return
        saveList(owner, (existing + batch).sortedBy(PendingTopicStudyBatch::createdAtMillis))
    }

    override fun pending(owner: String): List<PendingTopicStudyBatch> {
        val raw = prefs.getString(key(owner), null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let(::decode)
            }.sortedBy(PendingTopicStudyBatch::createdAtMillis)
        }.getOrDefault(emptyList())
    }

    override fun remove(owner: String, commandId: String) {
        val remaining = pending(owner).filterNot { it.commandId == commandId }
        if (remaining.isEmpty()) {
            prefs.edit().remove(key(owner)).apply()
        } else {
            saveList(owner, remaining)
        }
    }

    override fun clear(owner: String) {
        prefs.edit().remove(key(owner)).apply()
    }

    private fun saveList(owner: String, list: List<PendingTopicStudyBatch>) {
        val array = JSONArray().apply { list.forEach { put(encode(it)) } }
        prefs.edit().putString(key(owner), array.toString()).apply()
    }

    private fun key(owner: String) = "outbox:$owner"

    private fun encode(batch: PendingTopicStudyBatch): JSONObject = JSONObject().apply {
        put("commandId", batch.commandId)
        put("releaseId", batch.releaseId)
        put("topicId", batch.topicId)
        put("createdAtMillis", batch.createdAtMillis)
        put(
            "attempts",
            JSONArray().apply {
                batch.attempts.forEach { attempt ->
                    put(
                        JSONObject()
                            .put("meaningId", attempt.meaningId)
                            .put("outcome", attempt.outcome.name)
                            .put("occurredAtIso", attempt.occurredAtIso),
                    )
                }
            },
        )
    }

    private fun decode(json: JSONObject): PendingTopicStudyBatch? {
        val commandId = json.optString("commandId").takeIf(String::isNotBlank) ?: return null
        val releaseId = json.optString("releaseId").takeIf(String::isNotBlank) ?: return null
        val topicId = json.optString("topicId").takeIf(String::isNotBlank) ?: return null
        val attemptsArray = json.optJSONArray("attempts") ?: JSONArray()
        val attempts = (0 until attemptsArray.length()).mapNotNull { index ->
            val obj = attemptsArray.optJSONObject(index) ?: return@mapNotNull null
            val meaningId = obj.optString("meaningId").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val outcome = TopicStudyOutcome.entries.firstOrNull { it.name == obj.optString("outcome") }
                ?: return@mapNotNull null
            val occurredAtIso = obj.optString("occurredAtIso").takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            TopicStudyAttempt(meaningId = meaningId, outcome = outcome, occurredAtIso = occurredAtIso)
        }
        if (attempts.isEmpty()) return null
        return PendingTopicStudyBatch(
            commandId = commandId,
            releaseId = releaseId,
            topicId = topicId,
            attempts = attempts,
            createdAtMillis = json.optLong("createdAtMillis", 0L),
        )
    }
}
