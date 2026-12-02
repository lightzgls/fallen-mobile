package com.fallen.presentation.features.onboarding

import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.InterestDraft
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
        controller.toggleTopic("food_coffee")
        assertEquals(setOf("travel", "food_coffee"), controller.state.value.selectedTopicIds)
        assertEquals(2, controller.state.value.selectedCount)
        assertTrue(controller.state.value.canContinue)
        assertEquals(listOf("travel", "food_coffee"), store.read("guest").selectedTopicIds)

        controller.toggleTopic("travel")
        assertEquals(setOf("food_coffee"), controller.state.value.selectedTopicIds)
        assertEquals(listOf("food_coffee"), store.read("guest").selectedTopicIds)
    }

    @Test fun draftRestoresAndPreservesSelectionsAcrossLevelHandoffAndBack() {
        val store = FakeDraftStore()
        val first = InterestSelectionController("u1", store)
        first.toggleTopic("travel")
        first.toggleTopic("work")
        first.proceedToLevel()

        assertEquals(OnboardingStep.LEVEL_HANDOFF, first.state.value.step)
        first.backFromLevel()
        assertEquals(OnboardingStep.INTERESTS, first.state.value.step)
        assertEquals(setOf("travel", "work"), first.state.value.selectedTopicIds)

        val reopened = InterestSelectionController("u1", store)
        assertEquals(setOf("travel", "work"), reopened.state.value.selectedTopicIds)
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
