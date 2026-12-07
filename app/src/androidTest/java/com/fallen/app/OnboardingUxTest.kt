package com.fallen.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.data.local.InterestDraftStore
import com.fallen.data.store.SamplePlacementRepository
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.model.PlacementThresholds
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.LearningTopicsRepository
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.onboarding.InterestSelectionFlow
import com.fallen.presentation.features.onboarding.LevelPlacementFlow
import com.fallen.presentation.theme.FallenTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private class ErrorSpeechPlayer(private val errorMessage: String) : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
            onError(errorMessage)
        }
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun interestTopicsLoadErrorRetryAndDarkLargeFontFlow() {
        var calls = 0
        val topicsRepository = object : LearningTopicsRepository {
            override suspend fun listTopics(
                interestTopicIds: List<String>,
                useLearningProgress: Boolean,
            ): List<InterestTopic> {
                calls += 1
                if (calls == 1) throw IllegalStateException("Mạng tạm gián đoạn.")
                return DefaultInterestTopics
            }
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
                        speech = ErrorSpeechPlayer("unused"),
                        profileStore = MemoryProfileStore(),
                        placementRepository = SamplePlacementRepository(),
                        topicsRepository = topicsRepository,
                        onFinished = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("topics_load_error").assertIsDisplayed()
        compose.onNodeWithText("Chưa đồng bộ được chủ đề mới").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_skip").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("topic_card_travel").assertIsDisplayed()

        compose.onNodeWithText("Thử lại").performClick()
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithTag("topics_load_error").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(2, calls)

        compose.onNodeWithTag("topic_card_travel").performClick()
        compose.onNodeWithText("Đã chọn 1 chủ đề").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_continue").assertIsEnabled().performClick()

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
                    speech = ErrorSpeechPlayer("unused"),
                    profileStore = MemoryProfileStore(),
                    placementRepository = SamplePlacementRepository(),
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

    @Test fun placementAudioErrorResultPriorityAndLoadingLock() {
        val saveGate = CompletableDeferred<Unit>()
        val twoQuestionPack = PlacementTestPack(
            version = "remote-ux-v2",
            estimatedMinutes = 3,
            thresholds = PlacementThresholds(),
            questions = listOf(
                PlacementQuestion(
                    id = "q_listen",
                    skill = PlacementSkill.LISTENING,
                    prompt = "Nghe và chọn đáp án phù hợp",
                    options = listOf("Chuyến bay bị hoãn", "Cổng lên máy bay đã mở"),
                    correctIndex = 0,
                    targetLevel = CefrLevel.A2,
                    audioText = "Your flight is delayed by twenty minutes.",
                ),
                PlacementQuestion(
                    id = "q_read",
                    skill = PlacementSkill.READING,
                    prompt = "Đoạn văn nói về điều gì?",
                    options = listOf("Nhận phòng khách sạn", "Đặt vé tàu"),
                    correctIndex = 0,
                    targetLevel = CefrLevel.A2,
                    passage = "Please show your passport at the reception desk before check-in.",
                    targetWord = "reception",
                ),
            ),
            isRemoteGraded = true,
        )
        val placementRepository = object : PlacementRepository {
            override fun loadTest() = twoQuestionPack
            override suspend fun fetchTest() = twoQuestionPack
            override suspend fun gradeTest(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult {
                return PlacementResult(
                    level = CefrLevel.A2,
                    version = "remote-ux-v2",
                    totalCorrect = 1,
                    totalQuestions = 2,
                    scorePercent = 50,
                    skillScores = mapOf(
                        PlacementSkill.LISTENING to 40,
                        PlacementSkill.READING to 100,
                    ),
                    prioritySkills = listOf(PlacementSkill.LISTENING),
                    levelCorrectCounts = mapOf(CefrLevel.A2 to 1),
                )
            }

            override suspend fun saveEstimatedLevel(
                owner: String,
                pack: PlacementTestPack,
                answers: Map<String, Int>,
            ) {
                saveGate.await()
            }
        }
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
                        speech = ErrorSpeechPlayer("Không phát được âm thanh thử nghiệm"),
                        profileStore = MemoryProfileStore(),
                        placementRepository = placementRepository,
                        standalone = true,
                        onBack = {},
                        onFinished = { finished = true },
                    )
                }
            }
        }

        compose.onNodeWithTag("level_start_placement").performClick()
        compose.onNodeWithTag("placement_test_screen").assertIsDisplayed()
        compose.onNodeWithTag("placement_listen_normal").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("placement_listen_slow").assertHeightIsAtLeast(48.dp)

        compose.onNodeWithTag("placement_listen_normal").performClick()
        compose.onNodeWithTag("placement_audio_error").assertIsDisplayed()
        compose.onNodeWithText("Không phát được âm thanh thử nghiệm").assertIsDisplayed()

        compose.onNodeWithTag("placement_option_0").performScrollTo().performClick()
        compose.onNodeWithTag("placement_next").performClick()

        compose.onNodeWithText("Từ cần hiểu: reception").assertIsDisplayed()
        compose.onNodeWithTag("placement_option_0").performScrollTo().performClick()
        compose.onNodeWithTag("placement_submit").performClick()

        compose.onNodeWithTag("placement_result_screen").assertIsDisplayed()
        compose.onNodeWithText("Phiên bản đề: remote-ux-v2").assertDoesNotExist()
        compose.onNodeWithText("Phiên bản đề", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Ưu tiên ôn").assertIsDisplayed()
        compose.onNodeWithTag("placement_retake").assertHeightIsAtLeast(48.dp).assertIsEnabled()
        compose.onNodeWithTag("placement_choose_manually").assertHeightIsAtLeast(48.dp).assertIsEnabled()

        compose.onNodeWithTag("placement_finish").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertFalse(finished)
        compose.onNodeWithTag("placement_finish").assertIsNotEnabled()
        compose.onNodeWithTag("placement_retake").assertIsNotEnabled()
        compose.onNodeWithTag("placement_choose_manually").assertIsNotEnabled()

        saveGate.complete(Unit)
        compose.waitUntil(timeoutMillis = 3_000L) { finished }
        assertTrue(finished)
    }

    @Test fun placementResultBalancedSkillsShowsSuccessBanner() {
        val oneQuestionPack = PlacementTestPack(
            version = "sample-v1",
            estimatedMinutes = 2,
            thresholds = PlacementThresholds(),
            questions = listOf(
                PlacementQuestion(
                    id = "q1",
                    skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                    prompt = "Chọn nghĩa đúng",
                    options = listOf("Đúng", "Sai"),
                    correctIndex = 0,
                    targetLevel = CefrLevel.B1,
                ),
            ),
        )
        val repo = object : PlacementRepository {
            override fun loadTest() = oneQuestionPack
            override suspend fun fetchTest() = oneQuestionPack
            override suspend fun gradeTest(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult {
                return PlacementResult(
                    level = CefrLevel.B1,
                    version = "sample-v1",
                    totalCorrect = 1,
                    totalQuestions = 1,
                    scorePercent = 100,
                    skillScores = mapOf(PlacementSkill.VOCABULARY_IN_CONTEXT to 100),
                    prioritySkills = emptyList(),
                )
            }
        }

        compose.setContent {
            FallenTheme {
                LevelPlacementFlow(
                    owner = "ux-balanced",
                    selectedTopicIds = emptyList(),
                    selectedTopicLabels = emptyList(),
                    speech = ErrorSpeechPlayer("unused"),
                    profileStore = MemoryProfileStore(),
                    placementRepository = repo,
                    standalone = true,
                    onBack = {},
                    onFinished = {},
                )
            }
        }

        compose.onNodeWithTag("level_start_placement").performClick()
        compose.onNodeWithTag("placement_option_0").performClick()
        compose.onNodeWithTag("placement_submit").performClick()

        compose.onNodeWithTag("placement_result_screen").assertIsDisplayed()
        compose.onNodeWithText(
            "Các kỹ năng đều đạt kết quả tốt. Bạn sẵn sàng bắt đầu lộ trình phù hợp.",
        ).assertIsDisplayed()
    }
}
