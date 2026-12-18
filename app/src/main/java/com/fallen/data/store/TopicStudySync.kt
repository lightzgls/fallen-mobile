package com.fallen.data.store

import com.fallen.domain.port.TopicStudyUploader
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.port.TopicStudyOutbox
import kotlinx.coroutines.CancellationException

class TopicStudySync internal constructor(
    private val owner: String,
    private val outbox: TopicStudyOutbox,
    private val callable: LearningCallable,
    private val isSignedIn: () -> Boolean,
) : TopicStudyUploader {
    private val receipts = CommandReceipts(callable)

    override suspend fun flush() {
        if (!isSignedIn()) return
        val batches = outbox.pending(owner).sortedBy(PendingTopicStudyBatch::createdAtMillis)
        for (batch in batches) {
            val payload = mapOf(
                "releaseId" to batch.releaseId,
                "topicId" to batch.topicId,
                "attempts" to batch.attempts.map { attempt ->
                    mapOf(
                        "meaningId" to attempt.meaningId,
                        "outcome" to attempt.outcome.name,
                        "occurredAt" to attempt.occurredAtIso,
                    )
                },
            )
            try {
                receipts.submit("recordTopicStudy", batch.commandId, payload, "commandId")
                outbox.remove(owner, batch.commandId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: LearningException) {
                if (error.code in permanentErrors) {
                    outbox.remove(owner, batch.commandId)
                } else {
                    break
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    private companion object {
        val permanentErrors = setOf(
            "RELEASE_UNAVAILABLE",
            "VALIDATION_FAILED",
            "INVALID_ARGUMENT",
            "WORD_NOT_FOUND",
        )
    }
}
