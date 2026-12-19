package com.fallen.presentation.features.onboarding

import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.normalizeLegacyTopicIds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun loadsTheTopicsAndKeepsTheSelectionWhenLoadedAgain() = runBlocking {
        val controller = InterestSelectionController("guest", FakeDraftStore(), loadingTopics = true)
        val load: suspend () -> List<LearningTopic> = { topics.map { LearningTopic(it.id, it.titleVi) } }
        controller.loadTopics(load)
        assertEquals(topics.map(InterestTopic::id), controller.state.value.topics.map(InterestTopic::id))
        assertFalse(controller.state.value.loadingTopics)
        controller.toggleTopic("food")
        controller.loadTopics(load)
        assertEquals(setOf("food"), controller.state.value.selectedTopicIds)
    }

    @Test fun reportsTheErrorWhenTheContentCannotBeRead() = runBlocking {
        val controller = InterestSelectionController("guest", FakeDraftStore(), loadingTopics = true)
        controller.loadTopics { error("unreadable") }
        assertTrue(controller.state.value.topics.isEmpty())
        assertFalse(controller.state.value.loadingTopics)
        assertEquals("Hãy thử lại.", controller.state.value.topicsError)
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
