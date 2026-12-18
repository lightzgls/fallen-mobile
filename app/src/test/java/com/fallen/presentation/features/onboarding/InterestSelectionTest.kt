package com.fallen.presentation.features.onboarding

import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.LearningTopicsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestSelectionTest {
    private val topics = listOf(
        InterestTopic("travel", "Du lịch", "Travel", "", cardHeightDp = 180),
        InterestTopic("food", "Ăn uống", "Food", "", cardHeightDp = 180),
        InterestTopic("camping", "Cắm trại", "Camping", "", cardHeightDp = 180),
        InterestTopic("nature", "Thiên nhiên", "Nature", "", cardHeightDp = 180),
    )
    private class FakeDraftStore : InterestDraftStore {
        val data = mutableMapOf<String, InterestDraft>()
        override fun read(owner: String) = data[owner] ?: InterestDraft()
        override fun hasDraftOrDecision(owner: String) = owner in data
        override fun save(owner: String, draft: InterestDraft) { data[owner] = draft }
        override fun clear(owner: String) { data.remove(owner) }
    }

    @Test fun multiSelectAndDeselectUpdatesStateAndPersistsDraft() {
        val store = FakeDraftStore()
        val controller = InterestSelectionController("guest", store)
        controller.replaceTopics(topics)

        controller.toggleTopic("travel")
        controller.toggleTopic("food")
        assertEquals(setOf("travel", "food"), controller.state.value.selectedTopicIds)
        assertEquals(2, controller.state.value.selectedCount)
        assertTrue(controller.state.value.canContinue)
        assertEquals(listOf("travel", "food"), store.read("guest").selectedTopicIds)

        controller.toggleTopic("travel")
        assertEquals(setOf("food"), controller.state.value.selectedTopicIds)
        assertEquals(listOf("food"), store.read("guest").selectedTopicIds)
    }

    @Test fun draftRestoresAndPreservesSelectionsAcrossLevelHandoffAndBack() {
        val store = FakeDraftStore()
        val first = InterestSelectionController("u1", store)
        first.replaceTopics(topics)
        first.toggleTopic("travel")
        first.toggleTopic("camping")
        first.proceedToLevel()

        assertEquals(OnboardingStep.LEVEL_HANDOFF, first.state.value.step)
        first.backFromLevel()
        assertEquals(OnboardingStep.INTERESTS, first.state.value.step)
        assertEquals(setOf("travel", "camping"), first.state.value.selectedTopicIds)

        val reopened = InterestSelectionController("u1", store, loadingTopics = true)
        assertTrue(reopened.state.value.topics.isEmpty())
        assertFalse(reopened.state.value.canContinue)
        reopened.replaceTopics(topics)
        assertEquals(setOf("travel", "camping"), reopened.state.value.selectedTopicIds)
    }

    @Test fun replaceTopicsUpdatesCatalogAndNormalizesLegacyIds() {
        val normalized = normalizeLegacyTopicIds(listOf("food_coffee", "daily_life", "nature", "travel", "food"))
        assertEquals(listOf("food", "daily", "camping", "travel"), normalized)

        val store = FakeDraftStore()
        val controller = InterestSelectionController("u2", store)
        controller.replaceTopics(topics)
        controller.toggleTopic("travel")
        controller.replaceTopics(
            listOf(
                InterestTopic("travel", "Du lịch", "Travel", "Sân bay", null, 180),
                InterestTopic("science", "Khoa học", "Science", "Mới", null, 180),
            ),
        )
        assertEquals(listOf("travel", "science"), controller.state.value.topics.map(InterestTopic::id))
        assertEquals(setOf("travel"), controller.state.value.selectedTopicIds)
        controller.toggleTopic("science")
        assertEquals(setOf("travel", "science"), controller.state.value.selectedTopicIds)
    }

    @Test fun restoresCatalogIdsWithoutRewritingRealTopicsToLegacyAliases() {
        val store = FakeDraftStore()
        store.save("u3", InterestDraft(selectedTopicIds = listOf("nature", "food_coffee")))
        val controller = InterestSelectionController("u3", store, loadingTopics = true)

        controller.replaceTopics(topics)

        assertEquals(setOf("nature", "food"), controller.state.value.selectedTopicIds)
    }

    private fun repository(server: CompletableDeferred<List<InterestTopic>>, onDevice: List<InterestTopic>) =
        object : LearningTopicsRepository {
            override suspend fun listTopics(interestTopicIds: List<String>, useLearningProgress: Boolean) = server.await()
            override suspend fun localTopics() = onDevice
        }

    @Test fun showsDeviceTopicsBeforeTheServerAnswersAndKeepsThemWhenItFails() = runBlocking {
        val controller = InterestSelectionController("guest", FakeDraftStore(), loadingTopics = true)
        val server = CompletableDeferred<List<InterestTopic>>()
        val load = launch { controller.loadTopicsAsync(repository(server, topics.take(2))) }
        yield()
        assertEquals(listOf("travel", "food"), controller.state.value.topics.map(InterestTopic::id))
        assertFalse(controller.state.value.loadingTopics)

        server.completeExceptionally(IllegalStateException("backend unreachable"))
        load.join()
        assertEquals(listOf("travel", "food"), controller.state.value.topics.map(InterestTopic::id))
        assertNull(controller.state.value.topicsError)
    }

    @Test fun serverTopicsReplaceDeviceTopicsAndKeepTheSelection() = runBlocking {
        val controller = InterestSelectionController("guest", FakeDraftStore(), loadingTopics = true)
        val server = CompletableDeferred<List<InterestTopic>>()
        val load = launch { controller.loadTopicsAsync(repository(server, topics.take(2))) }
        yield()
        controller.toggleTopic("food")

        server.complete(topics)
        load.join()
        assertEquals(topics.map(InterestTopic::id), controller.state.value.topics.map(InterestTopic::id))
        assertEquals(setOf("food"), controller.state.value.selectedTopicIds)
    }

    @Test fun reportsTheErrorWhenNeitherTheDeviceNorTheServerHasTopics() = runBlocking {
        val controller = InterestSelectionController("guest", FakeDraftStore(), loadingTopics = true)
        val server = CompletableDeferred<List<InterestTopic>>()
        server.completeExceptionally(IllegalStateException("backend unreachable"))
        controller.loadTopicsAsync(repository(server, emptyList()))
        assertTrue(controller.state.value.topics.isEmpty())
        assertFalse(controller.state.value.loadingTopics)
        assertEquals("Kiểm tra kết nối rồi thử lại.", controller.state.value.topicsError)
    }

    @Test fun skipPersistsSkippedDecisionPerOwner() {
        val store = FakeDraftStore()
        val controller = InterestSelectionController("guest", store)
        controller.skip()

        assertTrue(store.hasDraftOrDecision("guest"))
        assertTrue(store.read("guest").skipped)
        assertFalse(store.read("guest").completed)
        assertFalse(store.hasDraftOrDecision("other-user"))
    }
}
