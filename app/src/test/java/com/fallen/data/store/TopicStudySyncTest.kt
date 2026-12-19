package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import com.fallen.domain.port.TopicStudyOutbox
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicStudySyncTest {
    private class FakeOutbox : TopicStudyOutbox {
        val batches = mutableListOf<PendingTopicStudyBatch>()
        override suspend fun enqueue(owner: String, batch: PendingTopicStudyBatch) {
            if (batches.none { it.commandId == batch.commandId }) batches += batch
        }
        override suspend fun pending(owner: String) = batches.sortedBy(PendingTopicStudyBatch::createdAtMillis)
        override suspend fun remove(owner: String, commandId: String) {
            batches.removeAll { it.commandId == commandId }
        }
        override suspend fun clear(owner: String) { batches.clear() }
    }

    @Test fun flushesInOrderReusesCommandIdAndDropsPermanentErrors() = runBlocking {
        val outbox = FakeOutbox()
        outbox.enqueue(
            "uid-1",
            PendingTopicStudyBatch(
                commandId = "cmd-1",
                releaseId = "personalization-pilot-v2",
                topicId = "travel",
                attempts = listOf(TopicStudyAttempt("ticket-m1", TopicStudyOutcome.LEARNED, "2026-12-03T10:00:00Z")),
                createdAtMillis = 1_000L,
            ),
        )
        outbox.enqueue(
            "uid-1",
            PendingTopicStudyBatch(
                commandId = "cmd-2",
                releaseId = "old-release",
                topicId = "food",
                attempts = listOf(TopicStudyAttempt("coffee-m1", TopicStudyOutcome.REMEMBERED, "2026-12-03T10:05:00Z")),
                createdAtMillis = 2_000L,
            ),
        )

        var cmd1FailuresRemaining = 2
        val recordedCommands = mutableListOf<String>()
        val callable = LearningCallable { name, payload ->
            when (name) {
                "recordTopicStudy" -> {
                    val cmd = payload["commandId"] as String
                    recordedCommands += cmd
                    if (cmd == "cmd-1" && cmd1FailuresRemaining > 0) {
                        cmd1FailuresRemaining--
                        throw LearningException("UNAVAILABLE", "offline")
                    }
                    if (cmd == "cmd-2") {
                        throw LearningException("RELEASE_UNAVAILABLE", "stale release")
                    }
                    mapOf("learned" to 1, "reviews" to 0, "affectedTopicIds" to listOf("travel"))
                }
                "getCommandStatus" -> mapOf("status" to "ABSENT")
                else -> error("Unexpected callable $name")
            }
        }

        val sync = TopicStudySync("uid-1", outbox, callable) { true }

        // First flush fails transiently (initial + CommandReceipts immediate retry) and keeps FIFO queue intact
        sync.flush()
        assertEquals(listOf("cmd-1", "cmd-2"), outbox.pending("uid-1").map { it.commandId })

        // Second flush succeeds on cmd-1 and drops cmd-2 on permanent RELEASE_UNAVAILABLE
        sync.flush()
        assertTrue(outbox.pending("uid-1").isEmpty())
        assertEquals(listOf("cmd-1", "cmd-1", "cmd-1", "cmd-2"), recordedCommands)
    }
}
