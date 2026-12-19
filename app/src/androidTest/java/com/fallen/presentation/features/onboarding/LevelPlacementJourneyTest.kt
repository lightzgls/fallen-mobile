package com.fallen.presentation.features.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementBank
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.presentation.features.onboarding.LevelPlacementFlow
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LevelPlacementJourneyTest {
    @get:Rule val compose = createComposeRule()

    private class MemoryProfileStore : LearnerProfileStore {
        val profiles = mutableMapOf<String, LearnerProfile>()
        override fun read(owner: String) = profiles[owner] ?: LearnerProfile()
        override fun save(owner: String, profile: LearnerProfile) { profiles[owner] = profile }
        override fun clear(owner: String) { profiles.remove(owner) }
    }

    @Test fun selfSelectLevelSavesProfile() {
        val store = MemoryProfileStore()
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LevelPlacementFlow(
                    owner = "self-user",
                    selectedTopicIds = listOf("travel", "work"),
                    selectedTopicLabels = listOf("Du lịch", "Công việc & Văn phòng"),
                    profileStore = store,
                    standalone = false,
                    onBack = {},
                    onFinished = { finished = true },
                )
            }
        }

        compose.onNodeWithTag("level_confirm_manual").assertIsNotEnabled()
        compose.onNodeWithTag("level_option_A2").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("level_confirm_manual").assertIsEnabled().performClick()

        assertTrue(finished)
        val saved = store.read("self-user")
        assertEquals(CefrLevel.A2, saved.level)
        assertEquals(LevelSource.SELF_SELECTED, saved.levelSource)
        assertEquals(listOf("travel", "work"), saved.selectedTopicIds)
    }

    @Test fun placementTestIsGradedOnTheDeviceAndSaved() {
        val store = MemoryProfileStore()
        val questions = PlacementBank.test.questions
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LevelPlacementFlow(
                    owner = "test-user",
                    selectedTopicIds = listOf("travel"),
                    selectedTopicLabels = listOf("Du lịch"),
                    profileStore = store,
                    standalone = true,
                    onBack = {},
                    onFinished = { finished = true },
                )
            }
        }

        compose.onNodeWithTag("level_start_placement").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("placement_test_screen").fetchSemanticsNodes().isNotEmpty()
        }

        questions.forEachIndexed { index, question ->
            // The last answer is "don't know", which counts as wrong.
            val option = if (index < questions.lastIndex) "placement_option_${question.correctIndex}" else "placement_option_dont_know"
            compose.onNodeWithTag(option).performScrollTo().performClick()
            if (index < questions.lastIndex) {
                compose.onNodeWithTag("placement_next").performClick()
            } else {
                compose.onNodeWithTag("placement_submit").assertIsEnabled().performClick()
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("placement_result_screen").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Đúng 11/12 câu (91%)").assertIsDisplayed()
        compose.onNodeWithText("B1: 3 câu đúng").assertIsDisplayed()
        compose.onNodeWithTag("placement_finish").performClick()

        assertTrue(finished)
        val saved = store.read("test-user")
        assertEquals(CefrLevel.B1, saved.level)
        assertEquals(LevelSource.PLACEMENT_TEST, saved.levelSource)
        assertEquals("en-vocab-v2", saved.placementVersion)
        assertEquals(91, saved.lastScorePercent)
    }
}
