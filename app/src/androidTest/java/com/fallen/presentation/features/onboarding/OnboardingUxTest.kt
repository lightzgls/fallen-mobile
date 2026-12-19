package com.fallen.presentation.features.onboarding

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.testing.studyPreview
import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.PlacementBank
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.presentation.features.onboarding.InterestSelectionFlow
import com.fallen.presentation.features.onboarding.LevelPlacementFlow
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingUxTest {
    @get:Rule val compose = createComposeRule()

    private class MemoryDraftStore : InterestDraftStore {
        private val drafts = mutableMapOf<String, InterestDraft>()
        override fun read(owner: String) = drafts[owner] ?: InterestDraft()
        override fun hasDraftOrDecision(owner: String) = owner in drafts
        override fun save(owner: String, draft: InterestDraft) {
            drafts[owner] = draft
        }
        override fun clear(owner: String) {
            drafts.remove(owner)
        }
    }

    private class MemoryProfileStore : LearnerProfileStore {
        private val profiles = mutableMapOf<String, LearnerProfile>()
        override fun read(owner: String) = profiles[owner] ?: LearnerProfile()
        override fun save(owner: String, profile: LearnerProfile) {
            profiles[owner] = profile
        }
        override fun clear(owner: String) {
            profiles.remove(owner)
        }
    }

    @Test fun interestTopicsLoadErrorRetryAndDarkLargeFontFlow() {
        var calls = 0
        val loadTopics: suspend () -> List<LearningTopic> = {
            calls += 1
            if (calls == 1) throw IllegalStateException("Không đọc được nội dung.")
            interestTestTopics
        }

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
                ) {
                    InterestSelectionFlow(
                        owner = "ux-user",
                        store = MemoryDraftStore(),
                        profileStore = MemoryProfileStore(),
                        topics = loadTopics,
                        onFinished = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("topics_load_error").assertIsDisplayed()
        compose.onNodeWithText("Chưa tải được chủ đề").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("topic_card_travel").assertDoesNotExist()

        compose.onNodeWithText("Thử lại").performClick()
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithTag("topics_load_error").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(2, calls)

        compose.studyPreview("interests")
        compose.onNodeWithTag("topic_card_travel").performClick()
        compose.onNodeWithText("Đã chọn 1 chủ đề").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_continue").assertIsEnabled().performClick()

        compose.studyPreview("level")
        compose.onNodeWithTag("onboarding_level_step").assertIsDisplayed()
        compose.onNodeWithText("Chỉnh lại").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_back_to_interests")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        compose.onNodeWithTag("topic_card_travel").assertIsDisplayed()
    }

    @Test fun levelChoiceEmptyTopicsShowsCompactAction() {
        var backClicks = 0
        compose.setContent {
            FallenTheme {
                LevelPlacementFlow(
                    owner = "ux-empty-topics",
                    selectedTopicIds = emptyList(),
                    selectedTopicLabels = emptyList(),
                    profileStore = MemoryProfileStore(),
                    standalone = false,
                    onBack = { backClicks++ },
                    onFinished = {},
                )
            }
        }

        compose.onNodeWithText("Sở thích học tập").assertIsDisplayed()
        compose.onNodeWithText("Chọn ngay").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_back_to_interests")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, backClicks)
    }

    @Test fun placementTestAndResultFitLargeTextInTheDark() {
        var finished = false
        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
                ) {
                    LevelPlacementFlow(
                        owner = "ux-placement",
                        selectedTopicIds = listOf("travel"),
                        selectedTopicLabels = listOf("Du lịch"),
                        profileStore = MemoryProfileStore(),
                        standalone = true,
                        onBack = {},
                        onFinished = { finished = true },
                    )
                }
            }
        }

        compose.onNodeWithTag("level_start_placement").performClick()
        val questions = PlacementBank.test.questions
        questions.forEachIndexed { index, question ->
            compose.onNodeWithText("Từ cần hiểu: ${question.targetWord}").assertIsDisplayed()
            val chosen = if (index < 6) question.correctIndex else (question.correctIndex + 1) % question.options.size
            compose.onNodeWithTag("placement_option_$chosen").performScrollTo().performClick()
            compose.onNodeWithTag(if (index < questions.lastIndex) "placement_next" else "placement_submit").performClick()
        }

        compose.onNodeWithTag("placement_result_screen").assertIsDisplayed()
        compose.onNodeWithText("Trình độ gợi ý · A2").assertIsDisplayed()
        compose.onNodeWithText("Đúng 6/12 câu (50%)").assertIsDisplayed()
        compose.onNodeWithTag("placement_retake").assertHeightIsAtLeast(48.dp).assertIsEnabled()
        compose.onNodeWithTag("placement_choose_manually").assertHeightIsAtLeast(48.dp).assertIsEnabled()
        compose.onNodeWithTag("placement_finish").assertIsEnabled().performClick()
        assertTrue(finished)
    }
}
