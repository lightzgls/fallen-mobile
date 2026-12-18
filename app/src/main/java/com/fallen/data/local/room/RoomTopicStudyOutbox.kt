package com.fallen.data.local.room

import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import com.fallen.domain.port.TopicStudyOutbox
import org.json.JSONArray
import org.json.JSONObject

internal class RoomTopicStudyOutbox(private val dao: TopicStudyOutboxDao) : TopicStudyOutbox {
    override suspend fun enqueue(owner: String, batch: PendingTopicStudyBatch) {
        if (batch.attempts.isEmpty()) return
        dao.insert(
            PendingTopicStudy(
                ownerId = owner,
                commandId = batch.commandId,
                topicId = batch.topicId,
                releaseId = batch.releaseId,
                createdAtMillis = batch.createdAtMillis,
                attemptsJson = encode(batch.attempts),
            ),
        )
    }

    override suspend fun pending(owner: String): List<PendingTopicStudyBatch> =
        dao.pending(owner).mapNotNull { row ->
            val attempts = runCatching { decode(row.attemptsJson) }.getOrDefault(emptyList())
            if (attempts.isEmpty()) return@mapNotNull null
            PendingTopicStudyBatch(
                commandId = row.commandId,
                releaseId = row.releaseId,
                topicId = row.topicId,
                attempts = attempts,
                createdAtMillis = row.createdAtMillis,
            )
        }

    override suspend fun remove(owner: String, commandId: String) = dao.remove(owner, commandId)

    override suspend fun clear(owner: String) = dao.clear(owner)

    private fun encode(attempts: List<TopicStudyAttempt>): String = JSONArray().apply {
        attempts.forEach { attempt ->
            put(
                JSONObject()
                    .put("meaningId", attempt.meaningId)
                    .put("outcome", attempt.outcome.name)
                    .put("occurredAtIso", attempt.occurredAtIso),
            )
        }
    }.toString()

    private fun decode(json: String): List<TopicStudyAttempt> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val meaningId = item.optString("meaningId").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val outcome = TopicStudyOutcome.entries.firstOrNull { it.name == item.optString("outcome") }
                ?: return@mapNotNull null
            val occurredAtIso = item.optString("occurredAtIso").takeIf(String::isNotBlank) ?: return@mapNotNull null
            TopicStudyAttempt(meaningId = meaningId, outcome = outcome, occurredAtIso = occurredAtIso)
        }
    }
}
