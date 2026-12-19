package com.fallen.presentation.features.study

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.DuePage
import com.fallen.domain.model.DueWord
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingContext
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.SavedWord
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.StudyResult
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.presentation.components.RatingButton
import com.fallen.presentation.features.study.DueContent
import com.fallen.presentation.features.study.FlashcardMotionController
import com.fallen.presentation.features.study.ResultContent
import com.fallen.presentation.features.study.StudyContent
import com.fallen.presentation.features.study.StudyUiState
import com.fallen.presentation.features.vocabulary.SavedContent
import com.fallen.presentation.features.vocabulary.VocabularyUiState
import com.fallen.presentation.theme.FallenTheme
import com.fallen.presentation.theme.LocalStudyPreferences
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VocabularyStudyUxTest {
    @get:Rule val compose = createComposeRule()

    private fun sampleWords(count: Int): List<Word> = (1..count).map { idx ->
        Word(
            id = "w$idx",
            version = 1,
            spelling = "word$idx",
            phonetic = "/wɜːd$idx/",
            meanings = listOf(Meaning("m$idx", "noun", "nghĩa mẫu $idx")),
        )
    }

    @Test
    fun studyScreenKeepsCardHeightStableOnFlipAndShowsAccessibleErrorBanners() {
        val words = sampleWords(3)
        val session = StudySession("s1", false, StudySource("travel", "r1"), words)
        var uiState by mutableStateOf(
            StudyUiState(
                session = session,
                studyIndex = 0,
                flipped = false,
                revealedOnce = false,
            ),
        )
        var retryRatings by mutableIntStateOf(0)
        var endRetries by mutableIntStateOf(0)
        var conflictResolves by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
                ) {
                    val motion = remember { FlashcardMotionController() }
                    Column(Modifier.fillMaxSize()) {
                        StudyContent(
                            uiState = uiState,
                            motion = motion,
                            onBack = {},
                            onAskEnd = {},
                            onToggleAutoRead = {},
                            onFlip = {
                                uiState = uiState.copy(flipped = !uiState.flipped, revealedOnce = true)
                            },
                            onRetryRating = { retryRatings++ },
                            onEndSession = { endRetries++ },
                            onResolveConflict = { conflictResolves++ },
                            onRetryTopicWords = {},
                            deckContent = { m -> Box(m.testTag("study_card")) },
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("stop_study").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("study_options").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        val beforeHeight = compose.onNodeWithTag("study_card").fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("flip_card").assertHeightIsAtLeast(48.dp).performClick()
        val afterHeight = compose.onNodeWithTag("study_card").fetchSemanticsNode().boundsInRoot.height
        assertTrue(
            "Card height must remain stable on flip ($beforeHeight vs $afterHeight)",
            abs(beforeHeight - afterHeight) <= 2f,
        )

        val req = RatingRequest("s1", "w1", RatingChoice.REMEMBERED, "ev1", RatingContext(0))
        uiState = uiState.copy(pendingRating = req, error = "Mạng lỗi.")
        compose.onNodeWithTag("study_rating_error_banner").assertIsDisplayed()
        compose.onNodeWithText("Thử lại đánh giá").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retryRatings)

        uiState = uiState.copy(pendingRating = null, awaitingResult = true, error = "Lưu thất bại.")
        compose.onNodeWithTag("study_end_error_banner").assertIsDisplayed()
        compose.onNodeWithText("Thử lại kết thúc buổi học").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, endRetries)

        uiState = uiState.copy(awaitingResult = false, conflict = true, error = "Dữ liệu học đã thay đổi.")
        compose.onNodeWithTag("study_conflict_banner").assertIsDisplayed()
        compose.onNodeWithText("Kết thúc buổi này và tải lại danh sách").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, conflictResolves)
    }

    @Test
    fun unifiedResultScreenShowsSegmentedBreakdownAndReviewList() {
        val words = sampleWords(3)
        val session = StudySession("s-topic", false, StudySource("topic:food", "r1"), words)
        val result = StudyResult(
            sessionId = "s-topic",
            planned = 3,
            rated = 3,
            remembered = 2,
            notRemembered = 1,
            unrated = 0,
            forgottenWordIds = listOf("w3"),
        )
        var doneClicks by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                        ResultContent(
                            uiState = StudyUiState(session = session, result = result),
                            topicStudy = true,
                            recommended = false,
                            practiceResult = null,
                            onBack = {},
                            onDone = { doneClicks++ },
                            onOpenWord = {},
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Đã học 3 thẻ").assertIsDisplayed()
        compose.onNodeWithText("Chưa đánh giá").assertIsDisplayed()
        compose.onNodeWithTag("result_remembered").assertTextEquals("2")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_unrated").assertTextEquals("0")
        compose.onNodeWithText("Cần ôn thêm").assertIsDisplayed()
        compose.onNodeWithTag("word_w3").assertIsDisplayed()
        compose.onNodeWithTag("results_done").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, doneClicks)
    }

    @Test
    fun dueScreenUsesLazyListAndEmptyCta() {
        val words = sampleWords(2)
        var uiState by mutableStateOf(
            VocabularyUiState(
                due = DuePage(emptyList(), "2026-12-08"),
                busy = false,
            ),
        )
        var backCalls by mutableIntStateOf(0)
        var startCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        DueContent(
                            uiState = uiState,
                            onBack = { backCalls++ },
                            onRetry = {},
                            onOpenWord = {},
                            onStartReview = { startCalls++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Đã ôn hết").assertIsDisplayed()
        compose.onNodeWithText("Về kho từ").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, backCalls)

        uiState = VocabularyUiState(
            due = DuePage(
                items = words.map { DueWord(it, "2026-12-08", 1, 1, "c1", 1) },
                asOfDay = "2026-12-08",
            ),
        )
        compose.onNodeWithTag("due_list").assertIsDisplayed()
        compose.onNodeWithText("2 từ đến hạn").assertIsDisplayed()
        compose.onNodeWithText("Cần ôn hôm nay").assertIsDisplayed()
        compose.onNodeWithTag("review_start").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, startCalls)
    }

    @Test
    fun savedScreenUsesFallenSearchFieldAndShowsFilterLoadingState() {
        val words = sampleWords(2)
        val savedItems = words.mapIndexed { i, w -> SavedWord(w.id, i + 1, w) }
        var uiState by mutableStateOf(
            VocabularyUiState(
                saved = savedItems,
                savedCount = 2,
                savedLoaded = true,
                savedCursor = "next-page",
                due = DuePage(emptyList(), "2026-12-08"),
            ),
        )
        var moreCalls by mutableIntStateOf(0)
        var removedId by mutableStateOf<String?>(null)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        SavedContent(
                            uiState = uiState,
                            onGoToSearch = {},
                            onOpenDue = {},
                            onStudySaved = {},
                            onMoreSaved = { moreCalls++ },
                            onRefreshSaved = {},
                            onOpenWord = {},
                            onSpeak = { _, _ -> },
                            onAskRemove = { removedId = it.wordId },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("2 từ").assertIsDisplayed()
        compose.onNodeWithTag("saved_list").performScrollToNode(hasTestTag("saved_search"))
        compose.onNodeWithTag("saved_search").performTextInput("zzzz")
        compose.onNodeWithTag("saved_list").performScrollToNode(hasTestTag("saved_filter_loading"))
        compose.onNodeWithTag("saved_filter_loading").assertIsDisplayed()
        assertTrue(moreCalls >= 1)

        uiState = uiState.copy(savedCursor = null)
        compose.onNodeWithText("Xóa bộ lọc").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("saved_list").performScrollToNode(hasTestTag("remove_saved_w1"))
        compose.onNodeWithTag("remove_saved_w1")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("w1", removedId)
    }

    @Test
    fun ratingButtonsKeepActiveColorsWhenFlippingAndDimOnlyWhenLocked() {
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RatingButton(
                        label = "Chưa nhớ",
                        enabled = true,
                        remembered = false,
                        modifier = Modifier.fillMaxWidth().testTag("btn_active"),
                        onClick = {},
                    )
                    RatingButton(
                        label = "Chưa nhớ",
                        enabled = false,
                        remembered = false,
                        modifier = Modifier.fillMaxWidth().testTag("btn_flipping"),
                        preserveActiveColors = true,
                        onClick = {},
                    )
                    RatingButton(
                        label = "Chưa nhớ",
                        enabled = false,
                        remembered = false,
                        modifier = Modifier.fillMaxWidth().testTag("btn_disabled"),
                        preserveActiveColors = false,
                        onClick = {},
                    )
                }
            }
        }

        val activeBg = compose.onNodeWithTag("btn_active").captureToImage().asAndroidBitmap().let { it.getPixel(it.width - 16, 16) }
        val flippingBg = compose.onNodeWithTag("btn_flipping").captureToImage().asAndroidBitmap().let { it.getPixel(it.width - 16, 16) }
        val disabledBg = compose.onNodeWithTag("btn_disabled").captureToImage().asAndroidBitmap().let { it.getPixel(it.width - 16, 16) }

        assertEquals("Flipping rating button must keep active container color", activeBg, flippingBg)
        assertNotEquals("Disabled rating button must dim when locked/pending", activeBg, disabledBg)
    }
}
