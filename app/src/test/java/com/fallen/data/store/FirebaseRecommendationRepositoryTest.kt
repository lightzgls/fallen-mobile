package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import com.fallen.domain.port.TopicStudyOutbox
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseRecommendationRepositoryTest {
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

    @Test fun fetchesDynamicTopicsAndAdaptiveRecommendationsFromBackend() = runBlocking {
        val calls = mutableListOf<Pair<String, Map<String, Any?>>>()
        val callable = LearningCallable { name, payload ->
            calls += name to payload
            when (name) {
                "getLearningTopics" -> mapOf(
                    "items" to listOf(
                        mapOf("id" to "travel", "title" to "Du lịch"),
                        mapOf("id" to "food", "title" to "Ăn uống"),
                        mapOf("id" to "culture", "title" to "Văn hóa mới"),
                    ),
                )
                "getLearningTopicRecommendations" -> mapOf(
                    "topicId" to "culture",
                    "cefrLevel" to "A1",
                    "effectiveCefrLevel" to "A2",
                    "releaseId" to "personalization-pilot-v2",
                    "items" to listOf(
                        mapOf(
                            "wordId" to "w-festival",
                            "wordVersion" to 3,
                            "meaningId" to "festival-m1",
                            "cefr" to "A2",
                            "isChallenge" to true,
                            "spelling" to "festival",
                            "phonetic" to "/ˈfestɪvəl/",
                            "meaning" to mapOf(
                                "id" to "festival-m1",
                                "partOfSpeech" to "noun",
                                "text" to "lễ hội",
                                "example" to "The lantern festival starts tonight.",
                                "exampleTranslation" to "Lễ hội đèn lồng bắt đầu tối nay.",
                                "imageAssetId" to "img-festival",
                            ),
                        ),
                    ),
                )
                "getPublicImageAsset" -> mapOf("url" to "http://localhost:9199/v0/b/demo/o/img-festival")
                else -> error("Unexpected callable $name")
            }
        }

        val repo = FirebaseRecommendationRepository(
            callable = callable,
            emulatorHost = "10.0.2.2",
            clock = { 50_000L },
        )

        val topics = repo.listTopics()
        assertEquals(listOf("travel", "food", "culture"), topics.map { it.id })
        assertEquals("Văn hóa mới", topics.last().titleVi)

        val session = repo.fetchSession(
            owner = "uid-123",
            profile = LearnerProfile(selectedTopicIds = listOf("culture", "legacy_unknown"), level = CefrLevel.A1),
            feedback = AdaptiveFeedbackSnapshot(completedSessionCount = 2),
        )

        val recommendCall = calls.last { it.first == "getLearningTopicRecommendations" }.second
        assertEquals("culture", recommendCall["topicId"])
        assertEquals("A1", recommendCall["cefrLevel"])
        assertEquals(listOf("culture"), recommendCall["interestTopicIds"])
        assertEquals(true, recommendCall["useLearningProgress"])
        assertEquals(null, recommendCall["excludeMeaningIds"])
        repo.fetchAlternative("uid-123", LearnerProfile(selectedTopicIds = listOf("culture")), AdaptiveFeedbackSnapshot(), setOf("m-festival"))
        val alternative = calls.last { it.first == "getLearningTopicRecommendations" }.second
        assertEquals(listOf("m-festival"), alternative["excludeMeaningIds"])

        assertEquals(CefrLevel.A2, session.effectiveLevel)
        assertEquals("personalization-pilot-v2", session.releaseId)
        assertEquals(1, session.items.size)
        assertTrue(session.items.single().isChallenge)
        assertEquals("http://10.0.2.2:9199/v0/b/demo/o/img-festival", session.items.single().image)
        assertNotNull(session.adaptationSummary)
        assertTrue(session.adaptationSummary!!.levelAdjusted)
        assertEquals(listOf("w-festival"), session.adaptationSummary!!.challengeWordIds)
    }

    @Test fun deviceTopicsComeFromTheOfflinePackWithoutCallingTheBackend() = runBlocking {
        val calls = mutableListOf<String>()
        val repo = FirebaseRecommendationRepository(
            callable = LearningCallable { name, _ -> calls += name; throw LearningException("UNAVAILABLE") },
            offlineTopics = { listOf(LearningTopic("food", "Ăn uống"), LearningTopic("travel", "Đi lại và du lịch")) },
        )

        assertEquals(listOf("food", "travel"), repo.localTopics().map { it.id })
        assertTrue(calls.isEmpty())
        assertEquals(listOf("food", "travel"), repo.listTopics().map { it.id })
        assertEquals(listOf("getLearningTopics"), calls)
    }

    @Test fun topicStudySyncFlushesOrderedReusesCommandIdAndDropsPermanentErrors() = runBlocking {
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
