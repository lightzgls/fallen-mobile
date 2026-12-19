package com.fallen.data.sample

import com.fallen.data.preferences.buildAdaptiveFeedbackSnapshot
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.AdaptiveSessionSourceType
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.SessionOutcomeRecord
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendedSessionCache
import com.fallen.presentation.features.home.RecommendedSessionController
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fallen.data.sample.SampleRecommendationRepository

class AdaptiveRecommendationTest {
    private class FakeFeedbackStore : AdaptiveFeedbackStore {
        private val data = mutableMapOf<String, MutableList<SessionOutcomeRecord>>()
        override fun record(owner: String, outcome: SessionOutcomeRecord) {
            data.getOrPut(owner) { mutableListOf() }.add(outcome)
        }
        override fun history(owner: String) = data[owner].orEmpty()
        override fun snapshot(owner: String) = buildAdaptiveFeedbackSnapshot(history(owner))
        override fun clear(owner: String) { data.remove(owner) }
    }

    private class FakeProfileStore(private val profile: LearnerProfile) : LearnerProfileStore {
        override fun read(owner: String) = profile
        override fun save(owner: String, profile: LearnerProfile) = Unit
        override fun clear(owner: String) = Unit
    }

    private class FakeSessionCache : RecommendedSessionCache {
        val data = mutableMapOf<String, RecommendedSession>()
        override fun read(owner: String) = data[owner]
        override fun save(owner: String, session: RecommendedSession) { data[owner] = session }
        override fun clear(owner: String) { data.remove(owner) }
    }

    private val repo = SampleRecommendationRepository(clock = { 99_000L })

    @Test fun snapshotAggregatesForgottenMasteredAndLearnedMeaningsAcrossSessions() {
        val session1 = SessionOutcomeRecord(
            sessionId = "s1",
            sourceType = AdaptiveSessionSourceType.RECOMMENDED,
            modelVersion = "demo-authored-v2",
            topicId = "travel",
            level = CefrLevel.A1,
            deliveredWordIds = listOf("ticket", "coffee"),
            deliveredMeaningIds = listOf("ticket-meaning", "coffee-meaning"),
            rememberedWordIds = listOf("coffee"),
            forgottenWordIds = listOf("ticket"),
            completedAtMillis = 1_000L,
        )
        val firstSnapshot = buildAdaptiveFeedbackSnapshot(listOf(session1))
        assertEquals(listOf("ticket"), firstSnapshot.forgottenWordIds)
        assertEquals(setOf("coffee"), firstSnapshot.masteredWordIds)
        assertEquals(setOf("ticket-meaning", "coffee-meaning"), firstSnapshot.learnedMeaningIds)
        assertEquals(50, firstSnapshot.recentAccuracyPercent)

        val session2 = SessionOutcomeRecord(
            sessionId = "s2",
            sourceType = AdaptiveSessionSourceType.SRS_REVIEW,
            modelVersion = "srs",
            deliveredWordIds = listOf("ticket"),
            deliveredMeaningIds = listOf("ticket-meaning"),
            rememberedWordIds = listOf("ticket"),
            forgottenWordIds = emptyList(),
            completedAtMillis = 2_000L,
        )
        val secondSnapshot = buildAdaptiveFeedbackSnapshot(listOf(session1, session2))
        assertTrue(secondSnapshot.forgottenWordIds.isEmpty())
        assertEquals(setOf("coffee", "ticket"), secondSnapshot.masteredWordIds)
        assertEquals(66, secondSnapshot.recentAccuracyPercent)
    }

    @Test fun nextSessionReinforcesForgottenWordsAndRotatesOutMasteredWords() = runBlocking {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2)
        val initial = repo.fetchSession("u1", profile)
        val initialIds = initial.items.map { it.wordId }
        val missed = initialIds.take(2)
        val mastered = initialIds.drop(2)

        val feedback = buildAdaptiveFeedbackSnapshot(
            listOf(
                SessionOutcomeRecord(
                    sessionId = initial.id,
                    sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                    modelVersion = initial.releaseId,
                    topicId = initial.topicId,
                    level = initial.level,
                    deliveredWordIds = initialIds,
                    rememberedWordIds = mastered,
                    forgottenWordIds = missed,
                    completedAtMillis = 10_000L,
                ),
            ),
        )

        val adapted = repo.fetchSession("u1", profile, feedback)
        val adaptedIds = adapted.items.map { it.wordId }
        assertEquals(8, adapted.wordCount)
        assertEquals(missed.reversed(), adaptedIds.take(2))
        assertTrue(adaptedIds.any { it !in initialIds.toSet() })
        assertNotNull(adapted.adaptationSummary)
        assertTrue(adapted.adaptationSummary!!.reasonLabel.contains("Ôn lại 2 từ chưa nhớ"))
        assertTrue(adapted.items.any { !it.image.isNullOrBlank() })
    }

    @Test fun highAccuracyStepsUpDifficultyAndMarksChallengeItems() = runBlocking {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A1)
        val initial = repo.fetchSession("u1", profile)
        val initialIds = initial.items.map { it.wordId }
        val feedback = buildAdaptiveFeedbackSnapshot(
            listOf(
                SessionOutcomeRecord(
                    sessionId = initial.id,
                    sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                    modelVersion = initial.releaseId,
                    topicId = initial.topicId,
                    level = CefrLevel.A1,
                    deliveredWordIds = initialIds,
                    rememberedWordIds = initialIds,
                    forgottenWordIds = emptyList(),
                    completedAtMillis = 10_000L,
                ),
            ),
        )

        val adapted = repo.fetchSession("u1", profile, feedback)
        assertEquals(CefrLevel.A2, adapted.effectiveLevel)
        assertTrue(adapted.adaptationSummary?.levelAdjusted == true)
        assertTrue(adapted.items.all { it.isChallenge })
        assertTrue(adapted.adaptationSummary!!.reasonLabel.contains("Tăng độ khó lên A2"))
    }

    @Test fun lowAccuracyStepsDownDifficultyTierAndReinforcesMissedWords() = runBlocking {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.B1)
        val initial = repo.fetchSession("u1", profile)
        val initialIds = initial.items.map { it.wordId }
        val feedback = buildAdaptiveFeedbackSnapshot(
            listOf(
                SessionOutcomeRecord(
                    sessionId = initial.id,
                    sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                    modelVersion = initial.releaseId,
                    topicId = initial.topicId,
                    level = CefrLevel.B1,
                    deliveredWordIds = initialIds,
                    rememberedWordIds = initialIds.take(2),
                    forgottenWordIds = initialIds.drop(2),
                    completedAtMillis = 10_000L,
                ),
            ),
        )

        val adapted = repo.fetchSession("u1", profile, feedback)
        assertEquals(CefrLevel.A2, adapted.effectiveLevel)
        assertTrue(adapted.adaptationSummary?.levelAdjusted == true)
        assertTrue(adapted.adaptationSummary!!.reasonLabel.contains("Hạ về A2"))
        assertFalse(adapted.adaptationSummary!!.reinforcedWordIds.isEmpty())
    }

    @Test fun recommendedSessionControllerRefreshesWithRecordedFeedback() = runBlocking {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2)
        val feedbackStore = FakeFeedbackStore()
        val cache = FakeSessionCache()
        val controller = RecommendedSessionController(
            owner = "u1",
            profileStore = FakeProfileStore(profile),
            repository = repo,
            cache = cache,
            feedbackStore = feedbackStore,
        )

        controller.refresh()
        val firstSession = controller.state.value.session!!
        assertEquals(null, firstSession.adaptationSummary)

        feedbackStore.record(
            "u1",
            SessionOutcomeRecord(
                sessionId = firstSession.id,
                sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                modelVersion = firstSession.releaseId,
                topicId = firstSession.topicId,
                level = firstSession.level,
                deliveredWordIds = firstSession.items.map { it.wordId },
                rememberedWordIds = firstSession.items.drop(1).map { it.wordId },
                forgottenWordIds = listOf(firstSession.items.first().wordId),
                completedAtMillis = 20_000L,
            ),
        )
        controller.refresh()

        val updatedSession = controller.state.value.session!!
        assertNotNull(updatedSession.adaptationSummary)
        assertTrue(updatedSession.adaptationSummary!!.reasonLabel.contains("Ôn lại 1 từ chưa nhớ"))
        assertEquals(firstSession.items.first().wordId, updatedSession.items.first().wordId)
    }
}
