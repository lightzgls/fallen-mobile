package com.fallen.app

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
import com.fallen.data.store.SamplePlacementRepository
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.model.PlacementThresholds
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.onboarding.LevelPlacementFlow
import com.fallen.presentation.theme.FallenTheme
import java.util.concurrent.atomic.AtomicInteger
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
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LevelPlacementFlow(
                    owner = "self-user",
                    selectedTopicIds = listOf("travel", "work"),
                    selectedTopicLabels = listOf("Du lịch", "Công việc & Văn phòng"),
                    speech = speech,
                    profileStore = store,
                    placementRepository = SamplePlacementRepository(),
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

    @Test fun placementTestCoversAllThreeSkillsGradesAndSavesResult() {
        val store = MemoryProfileStore()
        val repo = SamplePlacementRepository()
        val questions = repo.loadTest().questions
        val spokenCount = AtomicInteger()
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
                spokenCount.incrementAndGet()
            }
            override fun stop() = Unit
            override fun close() = Unit
        }
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LevelPlacementFlow(
                    owner = "test-user",
                    selectedTopicIds = listOf("travel"),
                    selectedTopicLabels = listOf("Du lịch"),
                    speech = speech,
                    profileStore = store,
                    placementRepository = repo,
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
            if (question.audioText != null) {
                compose.onNodeWithTag("placement_listen_normal").performScrollTo().performClick()
            }
            compose.onNodeWithTag("placement_option_${question.correctIndex}").performScrollTo().performClick()
            if (index < questions.lastIndex) {
                compose.onNodeWithTag("placement_next").performClick()
            } else {
                compose.onNodeWithTag("placement_submit").assertIsEnabled().performClick()
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("placement_result_screen").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Đúng 9/9 câu (100%)").assertIsDisplayed()
        compose.onNodeWithTag("placement_finish").performClick()

        assertTrue(finished)
        assertEquals(3, spokenCount.get())
        val saved = store.read("test-user")
        assertEquals(CefrLevel.B1, saved.level)
        assertEquals(LevelSource.PLACEMENT_TEST, saved.levelSource)
        assertEquals("sample-v1", saved.placementVersion)
        assertEquals(100, saved.lastScorePercent)
    }

    @Test fun remoteBackendPlacementSupportsDontKnowAndSavesLevel() {
        val store = MemoryProfileStore()
        var recordedDontKnow = false
        var savedEstimated = false
        val remoteRepo = object : PlacementRepository {
            override fun loadTest() = SamplePlacementRepository().loadTest()
            override suspend fun fetchTest() = PlacementTestPack(
                version = "en-vocab-v1",
                estimatedMinutes = 10,
                thresholds = PlacementThresholds(),
                questions = listOf(
                    PlacementQuestion(
                        id = "remote-q1",
                        skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                        prompt = "He showed great hospitality to the guests.",
                        options = listOf("lòng hiếu khách", "sự chậm trễ", "hành lý", "hóa đơn"),
                        correctIndex = -1,
                        targetLevel = CefrLevel.B1,
                        targetWord = "hospitality",
                    ),
                ),
                isRemoteGraded = true,
            )
            override suspend fun gradeTest(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult {
                recordedDontKnow = answers["remote-q1"] == DONT_KNOW_OPTION_INDEX
                return PlacementResult(
                    level = CefrLevel.A2,
                    version = "en-vocab-v1",
                    totalCorrect = 7,
                    totalQuestions = 12,
                    scorePercent = 58,
                    skillScores = mapOf(PlacementSkill.VOCABULARY_IN_CONTEXT to 58),
                    prioritySkills = listOf(PlacementSkill.VOCABULARY_IN_CONTEXT),
                    levelCorrectCounts = mapOf(CefrLevel.A1 to 4, CefrLevel.A2 to 3, CefrLevel.B1 to 0),
                )
            }
            override suspend fun saveEstimatedLevel(owner: String, pack: PlacementTestPack, answers: Map<String, Int>) {
                savedEstimated = true
            }
        }
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        var finished = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LevelPlacementFlow(
                    owner = "uid-remote",
                    selectedTopicIds = listOf("travel"),
                    selectedTopicLabels = listOf("Du lịch"),
                    speech = speech,
                    profileStore = store,
                    placementRepository = remoteRepo,
                    standalone = true,
                    onBack = {},
                    onFinished = { finished = true },
                )
            }
        }

        compose.onNodeWithTag("level_start_placement").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("placement_option_dont_know").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Từ cần hiểu: hospitality").assertIsDisplayed()
        compose.onNodeWithTag("placement_option_dont_know").performScrollTo().performClick()
        compose.onNodeWithTag("placement_submit").assertIsEnabled().performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("placement_result_screen").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("A2: 3 câu đúng").assertIsDisplayed()
        compose.onNodeWithTag("placement_finish").performClick()

        assertTrue(recordedDontKnow)
        assertTrue(savedEstimated)
        assertTrue(finished)
        assertEquals(CefrLevel.A2, store.read("uid-remote").level)
    }
}
