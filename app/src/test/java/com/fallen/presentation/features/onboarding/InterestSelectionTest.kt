package com.fallen.presentation.features.onboarding

import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun customTopicsSupportVietnameseAndEnglishWithValidation() {
        val store = FakeDraftStore()
        val controller = InterestSelectionController("u1", store)

        controller.setCustomInput("  du   lịch   biển  ")
        controller.addCustomTopic()
        assertEquals(listOf("du lịch biển"), controller.state.value.customTopics)
        assertEquals("", controller.state.value.customInput)
        assertNull(controller.state.value.inputError)

        controller.setCustomInput("Startup")
        controller.addCustomTopic()
        assertEquals(listOf("du lịch biển", "Startup"), controller.state.value.customTopics)

        // Case-insensitive duplicate rejection
        controller.setCustomInput("startup")
        controller.addCustomTopic()
        assertEquals(listOf("du lịch biển", "Startup"), controller.state.value.customTopics)
        assertEquals("Chủ đề này đã có trong danh sách.", controller.state.value.inputError)

        // Too-long rejection (> 40 chars)
        controller.setCustomInput("a".repeat(41))
        controller.addCustomTopic()
        assertEquals("Chủ đề tối đa 40 ký tự.", controller.state.value.inputError)

        // Blank input is ignored
        controller.setCustomInput("   ")
        controller.addCustomTopic()
        assertNull(controller.state.value.inputError)
    }

    @Test fun typingExistingPresetNameSelectsPresetCardInsteadOfDuplicating() {
        val store = FakeDraftStore()
        val controller = InterestSelectionController("u1", store)

        controller.setCustomInput("travel")
        controller.addCustomTopic()

        assertTrue("travel" in controller.state.value.selectedTopicIds)
        assertTrue(controller.state.value.customTopics.isEmpty())
        assertEquals("", controller.state.value.customInput)
    }

    @Test fun removingCustomChipUpdatesDraft() {
        val store = FakeDraftStore()
        val controller = InterestSelectionController("u1", store)
        controller.setCustomInput("Podcast")
        controller.addCustomTopic()
        assertEquals(listOf("Podcast"), controller.state.value.customTopics)

        controller.removeCustomTopic("Podcast")
        assertTrue(controller.state.value.customTopics.isEmpty())
        assertTrue(store.read("u1").customTopics.isEmpty())
    }

    @Test fun draftRestoresAndPreservesSelectionsAcrossLevelHandoffAndBack() {
        val store = FakeDraftStore()
        val first = InterestSelectionController("u1", store)
        first.toggleTopic("work")
        first.setCustomInput("Tiếng Anh phỏng vấn")
        first.addCustomTopic()
        first.proceedToLevel()

        assertEquals(OnboardingStep.LEVEL_HANDOFF, first.state.value.step)
        first.backFromLevel()
        assertEquals(OnboardingStep.INTERESTS, first.state.value.step)
        assertEquals(setOf("work"), first.state.value.selectedTopicIds)
        assertEquals(listOf("Tiếng Anh phỏng vấn"), first.state.value.customTopics)

        // Recreate controller for same owner to verify persisted draft restores
        val reopened = InterestSelectionController("u1", store)
        assertEquals(setOf("work"), reopened.state.value.selectedTopicIds)
        assertEquals(listOf("Tiếng Anh phỏng vấn"), reopened.state.value.customTopics)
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
