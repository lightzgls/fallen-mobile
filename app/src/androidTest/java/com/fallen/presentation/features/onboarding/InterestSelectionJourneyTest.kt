package com.fallen.presentation.features.onboarding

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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.presentation.features.onboarding.InterestSelectionFlow
import com.fallen.presentation.theme.FallenTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

internal val interestTestTopics = listOf(
    LearningTopic("travel", "Du lịch"),
    LearningTopic("food", "Ăn uống"),
    LearningTopic("camping", "Cắm trại"),
)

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

    private class MemoryProfileStore : LearnerProfileStore {
        val profiles = mutableMapOf<String, LearnerProfile>()
        override fun read(owner: String) = profiles[owner] ?: LearnerProfile()
        override fun save(owner: String, profile: LearnerProfile) { profiles[owner] = profile }
        override fun clear(owner: String) { profiles.remove(owner) }
    }

    @Test fun multiSelectTopicsAndBackFromLevelPreserveSelections() {
        val store = MemoryDraftStore()
        val profiles = MemoryProfileStore()
        var finished = false
        val response = CompletableDeferred<List<LearningTopic>>()
        compose.setContent {
            FallenTheme(darkTheme = false) {
                InterestSelectionFlow("journey-user", store, profiles, topics = { response.await() }) { finished = true }
            }
        }

        compose.onNodeWithTag("topics_loading").assertIsDisplayed()
        compose.onNodeWithTag("topic_card_travel").assertDoesNotExist()
        compose.onNodeWithTag("topic_card_food").assertDoesNotExist()
        compose.onNodeWithTag("onboarding_continue").assertIsNotEnabled()
        response.complete(interestTestTopics)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("topic_card_travel").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("topics_loading").assertDoesNotExist()
        compose.onNodeWithTag("interest_custom_input").assertDoesNotExist()
        compose.onNodeWithTag("onboarding_continue").assertIsNotEnabled()
        compose.onNodeWithTag("topic_card_travel").performClick().assertIsOn()
        compose.onNodeWithTag("topic_card_food").performClick().assertIsOn()

        compose.onNodeWithTag("onboarding_continue").assertIsEnabled().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("onboarding_level_step").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("onboarding_level_step").assertIsDisplayed()

        compose.onNodeWithTag("onboarding_back_to_interests").performClick()
        compose.onNodeWithTag("topic_card_travel").performScrollTo().assertIsOn()
        compose.onNodeWithTag("topic_card_food").performScrollTo().assertIsOn()
        compose.onNodeWithTag("topic_card_camping").assertIsOff()
        assertEquals(false, finished)
    }

    @Test fun skipMarksDraftSkippedAndDarkThemeRendersCleanly() {
        val store = MemoryDraftStore()
        val profiles = MemoryProfileStore()
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = true) {
                InterestSelectionFlow("dark-user", store, profiles, topics = { interestTestTopics }) { finished = true }
            }
        }

        compose.onNodeWithTag("topic_card_travel").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").performClick()
        assertTrue(finished)
        assertTrue(store.read("dark-user").skipped)
    }
}
