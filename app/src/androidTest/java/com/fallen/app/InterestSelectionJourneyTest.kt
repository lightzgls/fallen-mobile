package com.fallen.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import com.fallen.presentation.features.onboarding.InterestSelectionFlow
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InterestSelectionJourneyTest {
    @get:Rule val compose = createComposeRule()

    private class MemoryDraftStore : InterestDraftStore {
        val drafts = mutableMapOf<String, InterestDraft>()
        override fun read(owner: String) = drafts[owner] ?: InterestDraft()
        override fun hasDraftOrDecision(owner: String) = owner in drafts
        override fun save(owner: String, draft: InterestDraft) { drafts[owner] = draft }
        override fun clear(owner: String) { drafts.remove(owner) }
    }

    @Test fun multiSelectCustomTopicsAndBackFromLevelPreserveSelections() {
        val store = MemoryDraftStore()
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                InterestSelectionFlow("journey-user", store) { finished = true }
            }
        }

        compose.onNodeWithTag("onboarding_continue").assertIsNotEnabled()
        compose.onNodeWithTag("topic_card_travel").performClick().assertIsOn()
        compose.onNodeWithTag("topic_card_food_coffee").performClick().assertIsOn()

        compose.onNodeWithTag("interest_custom_input").performTextInput("du lịch bụi")
        compose.onNodeWithTag("interest_add_custom").performClick()
        compose.onNodeWithTag("custom_topic_du lịch bụi").assertIsDisplayed()

        compose.onNodeWithTag("interest_custom_input").performTextInput("podcasts")
        compose.onNodeWithTag("interest_add_custom").performClick()
        compose.onNodeWithTag("custom_topic_podcasts").assertIsDisplayed()

        compose.onNodeWithTag("onboarding_continue").assertIsEnabled().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("onboarding_level_step").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("onboarding_level_step").assertIsDisplayed()

        compose.onNodeWithTag("onboarding_back_to_interests").performClick()
        compose.onNodeWithTag("topic_card_travel").performScrollTo().assertIsOn()
        compose.onNodeWithTag("topic_card_food_coffee").performScrollTo().assertIsOn()
        compose.onNodeWithTag("topic_card_work").assertIsOff()
        compose.onNodeWithTag("custom_topic_du lịch bụi").assertIsDisplayed()
        compose.onNodeWithTag("custom_topic_podcasts").assertIsDisplayed()
        assertEquals(false, finished)
    }

    @Test fun skipMarksDraftSkippedAndDarkThemeRendersCleanly() {
        val store = MemoryDraftStore()
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = true) {
                InterestSelectionFlow("dark-user", store) { finished = true }
            }
        }

        compose.onNodeWithTag("topic_card_travel").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").performClick()
        assertTrue(finished)
        assertTrue(store.read("dark-user").skipped)
    }
}
