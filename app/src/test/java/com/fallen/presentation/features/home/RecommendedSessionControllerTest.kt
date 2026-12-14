package com.fallen.presentation.features.home

import com.fallen.data.store.SampleRecommendationRepository
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.AdaptiveSessionSourceType
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedSessionSource
import com.fallen.domain.model.SessionOutcomeRecord
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.RecommendedSessionCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendedSessionControllerTest {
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

    private val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2)
    private val sampleRepo = SampleRecommendationRepository(clock = { 5000L })

    @Test fun refreshSavesLiveSessionToCache() = runBlocking {
        val cache = FakeSessionCache()
        val controller = RecommendedSessionController("u1", FakeProfileStore(profile), sampleRepo, cache)

        controller.refresh()

        val state = controller.state.value
        assertEquals(RecommendedSessionSource.LIVE, state.source)
        assertFalse(state.loading)
        assertFalse(state.offlineFallback)
        assertNull(state.error)
        assertEquals(8, state.session?.wordCount)
        assertEquals(state.session, cache.read("u1"))
    }

    @Test fun manualRefreshKeepsSessionWhenNoAlternativeExists() = runBlocking {
        val cache = FakeSessionCache()
        val controller = RecommendedSessionController("u1", FakeProfileStore(profile), sampleRepo, cache)
        controller.refresh()
        val original = cache.read("u1")
        controller.refresh(manual = true)
        assertTrue(controller.state.value.unchanged)
        assertFalse(controller.state.value.loading)
        assertEquals(original, controller.state.value.session)
        assertEquals(original, cache.read("u1"))
    }

    @Test fun offlineFailureFallsBackToCachedSession() = runBlocking {
        val cache = FakeSessionCache()
        val cached = sampleRepo.fetchSession("u1", profile)
        cache.save("u1", cached)
        val failingRepo = object : RecommendationRepository {
            override suspend fun fetchSession(
                owner: String,
                profile: LearnerProfile,
                feedback: AdaptiveFeedbackSnapshot,
            ): RecommendedSession {
                error("offline")
            }
        }
        val controller = RecommendedSessionController("u1", FakeProfileStore(profile), failingRepo, cache)

        controller.refresh()

        val state = controller.state.value
        assertEquals(cached, state.session)
        assertEquals(RecommendedSessionSource.CACHED, state.source)
        assertTrue(state.offlineFallback)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test fun offlineFailureWithoutCacheShowsNonBlockingError() = runBlocking {
        val cache = FakeSessionCache()
        val failingRepo = object : RecommendationRepository {
            override suspend fun fetchSession(
                owner: String,
                profile: LearnerProfile,
                feedback: AdaptiveFeedbackSnapshot,
            ): RecommendedSession {
                error("offline")
            }
        }
        val controller = RecommendedSessionController("u1", FakeProfileStore(profile), failingRepo, cache)

        controller.refresh()

        val state = controller.state.value
        assertNull(state.session)
        assertFalse(state.loading)
        assertNotNull(state.error)
    }
}
