package com.fallen.presentation.features.onboarding

import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.normalizeLegacyTopicIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestSelectionTest {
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
        first.toggleTopic("travel")
        first.toggleTopic("camping")
        first.proceedToLevel()

        assertEquals(OnboardingStep.LEVEL_HANDOFF, first.state.value.step)
        first.backFromLevel()
        assertEquals(OnboardingStep.INTERESTS, first.state.value.step)
        assertEquals(setOf("travel", "camping"), first.state.value.selectedTopicIds)

        val reopened = InterestSelectionController("u1", store)
        assertEquals(setOf("travel", "camping"), reopened.state.value.selectedTopicIds)
    }

    @Test fun replaceTopicsUpdatesCatalogAndPreservesPublishedIds() {
        val normalized = normalizeLegacyTopicIds(listOf("food_coffee", "daily_life", "nature", "travel", "food"))
        assertEquals(listOf("food_coffee", "daily_life", "nature", "travel", "food"), normalized)

        val store = FakeDraftStore()
        val controller = InterestSelectionController("u2", store)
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
        controller.replaceTopics(listOf(InterestTopic("science", "Khoa học", "Science", "Mới", null, 180)))
        controller.toggleTopic("science")
        assertEquals(listOf("travel"), store.read("u2").selectedTopicIds)
        controller.replaceTopics(emptyList())
        assertTrue(controller.state.value.topics.isEmpty())
        assertEquals(setOf("travel"), controller.state.value.selectedTopicIds)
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
