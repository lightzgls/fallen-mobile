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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.local.InterestDraftStore
import com.fallen.data.store.SamplePlacementRepository
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.SpeechPlayer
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

    private class MemoryProfileStore : LearnerProfileStore {
        val profiles = mutableMapOf<String, LearnerProfile>()
        override fun read(owner: String) = profiles[owner] ?: LearnerProfile()
        override fun save(owner: String, profile: LearnerProfile) { profiles[owner] = profile }
        override fun clear(owner: String) { profiles.remove(owner) }
    }

    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun editingInterestsUpdatesTheProfileWithoutChangingPlacement() {
        val owner = "settings-user"
        val store = MemoryDraftStore()
        val profiles = MemoryProfileStore()
        val original = LearnerProfile(listOf("travel"), CefrLevel.B1, LevelSource.PLACEMENT_TEST,
            placementVersion = "placement-v2", lastScorePercent = 92)
        profiles.save(owner, original)
        store.save(owner, InterestDraft(selectedTopicIds = listOf("travel"), completed = true))
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                InterestSelectionFlow(owner, store, speech, profiles, SamplePlacementRepository(), editingExisting = true) { finished = true }
            }
        }

        compose.onNodeWithTag("topic_card_food").performScrollTo().performClick()
        compose.onNodeWithTag("topic_card_travel").performScrollTo().performClick()
        compose.onNodeWithTag("onboarding_save").assertIsDisplayed().performClick()
        assertTrue(finished)
        val updated = profiles.read(owner)
        assertEquals(original.copy(selectedTopicIds = listOf("food"), updatedAtMillis = updated.updatedAtMillis), updated)
    }

    @Test fun multiSelectTopicsAndBackFromLevelPreserveSelections() {
        val store = MemoryDraftStore()
        val profiles = MemoryProfileStore()
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                InterestSelectionFlow("journey-user", store, speech, profiles, SamplePlacementRepository()) { finished = true }
            }
        }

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
                InterestSelectionFlow("dark-user", store, speech, profiles, SamplePlacementRepository()) { finished = true }
            }
        }

        compose.onNodeWithTag("topic_card_travel").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").performClick()
        assertTrue(finished)
        assertTrue(store.read("dark-user").skipped)
    }
}
