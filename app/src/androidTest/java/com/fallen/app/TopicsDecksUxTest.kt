package com.fallen.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import com.fallen.domain.model.Deck
import com.fallen.domain.model.DeckProgress
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.SourceContent
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.presentation.features.decks.DeckContent
import com.fallen.presentation.features.decks.DecksContent
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.topics.TopicDetailContent
import com.fallen.presentation.features.topics.TopicsContent
import com.fallen.presentation.theme.FallenTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TopicsDecksUxTest {
    @get:Rule val compose = createComposeRule()

    private fun sampleWords(count: Int): List<Word> = (1..count).map { index ->
        Word(
            id = "w$index",
            version = 1,
            spelling = "word$index",
            phonetic = "/wɜːd$index/",
            meanings = listOf(Meaning("m$index", "noun", "nghĩa mẫu $index")),
        )
    }

    private fun assertNoClickableDescendants(node: SemanticsNode) {
        for (child in node.children) {
            assertFalse(
                "Expected zero nested clickable nodes inside featured card, found ${child.config}",
                child.config.contains(SemanticsActions.OnClick),
            )
            assertNoClickableDescendants(child)
        }
    }

    @Test
    fun featuredDeckHasSingleClickTargetAndAllFiveStatesWork() {
        val travel = Deck("travel", "r1", "Đi đây, đi đó", "Từ vựng cho các chuyến đi.", "Du lịch", count = 4)
        val work = Deck("work", "r1", "Ở nơi làm việc", "Từ vựng họp và lịch trình.", "Công việc", count = 3)
        var uiState by mutableStateOf(LearningUiState(decksLoading = true))
        var retryCalls by mutableIntStateOf(0)
        val opened = mutableListOf<String>()

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        DecksContent(
                            uiState = uiState,
                            onRetryDecks = { retryCalls++ },
                            onOpenDeck = { opened += it.id },
                        )
                    }
                }
            }
        }

        // Loading state should not display a premature "0 bộ từ" count pill.
        compose.onNodeWithText("0 bộ từ").assertDoesNotExist()

        // Empty state with CTA >= 48dp.
        uiState = LearningUiState(decksLoaded = true, decksLoading = false, decks = emptyList())
        compose.onNodeWithText("Chưa có bộ từ").assertIsDisplayed()
        compose.onNodeWithText("Tải lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retryCalls)

        // Error state when catalog is empty.
        uiState = LearningUiState(decksLoading = false, decksError = "Chưa kết nối được.")
        compose.onNodeWithText("Chưa kết nối được.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(2, retryCalls)

        // Offline/Stale state: warning banner sits above the deck cards.
        uiState = LearningUiState(
            decks = listOf(travel, work),
            decksLoaded = true,
            decksError = "Mất mạng.",
            deckProgress = mapOf("travel" to DeckProgress(2, 4)),
        )
        compose.onNodeWithTag("decks_offline_banner").assertIsDisplayed()
        val bannerBounds = compose.onNodeWithTag("decks_offline_banner").fetchSemanticsNode().boundsInRoot
        val cardBounds = compose.onNodeWithTag("deck_travel").fetchSemanticsNode().boundsInRoot
        assertTrue("Offline banner should appear above featured deck", bannerBounds.bottom <= cardBounds.top)

        // Loaded state: contextual pill + single clickable target on featured card.
        uiState = uiState.copy(decksError = null)
        compose.onNodeWithText("2 bộ từ").assertIsDisplayed()
        compose.onAllNodesWithText("2").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        compose.onNodeWithText("Đang học").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        assertNoClickableDescendants(compose.onNodeWithTag("deck_travel").fetchSemanticsNode())

        compose.onNodeWithText("Tiếp tục học").performClick()
        compose.onNodeWithTag("deck_travel").performClick()
        assertEquals(listOf("travel", "travel"), opened)
    }

    @Test
    fun deckScreenShowsTopErrorsEmptyStateAndAccessibleControls() {
        val deck = Deck("travel", "r1", "Đi đây, đi đó", "Mô tả ngắn.", "Du lịch", count = 4)
        var uiState by mutableStateOf(
            LearningUiState(
                deck = deck,
                source = null,
                busy = false,
                error = "Không tải được bộ từ.",
            ),
        )
        var retries by mutableIntStateOf(0)
        var dismissed by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        DeckContent(
                            uiState = uiState,
                            onBack = {},
                            onRetryDeck = { retries++ },
                            onStartDeck = { _, _ -> },
                            onOpenWord = {},
                            onPlayWord = {},
                            onDismissError = { dismissed++ },
                        )
                    }
                }
            }
        }

        // Initial load error appears immediately below Hero.
        compose.onNodeWithText("Không tải được bộ từ.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)

        // Empty deck state.
        uiState = LearningUiState(
            deck = deck.copy(count = 0),
            source = SourceContent(StudySource("travel", "r1"), emptyList()),
        )
        compose.onNodeWithText("Bộ từ chưa có từ vựng").assertIsDisplayed()
        compose.onNodeWithText("Tải lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(2, retries)

        // Loaded deck with action error + audio error visible above word rows.
        val words = sampleWords(4)
        uiState = LearningUiState(
            deck = deck,
            source = SourceContent(StudySource("travel", "r1"), words, nextWordId = "w2"),
            error = "Lỗi bắt đầu học.",
            audioError = "Chưa phát được âm thanh.",
        )
        compose.onNodeWithTag("deck_action_error").assertIsDisplayed()
        compose.onNodeWithTag("deck_audio_error").assertIsDisplayed()
        val audioErrBounds = compose.onNodeWithTag("deck_audio_error").fetchSemanticsNode().boundsInRoot
        val wordBounds = compose.onNodeWithTag("word_w1").fetchSemanticsNode().boundsInRoot
        assertTrue("Audio error should appear above word rows", audioErrBounds.bottom <= wordBounds.top)

        compose.onNodeWithTag("play_word_w1").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("study_from_word_w1").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Đóng").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, dismissed)

        compose.onNodeWithTag("restart_study").assertIsEnabled().performClick()
        compose.onNodeWithText("Học lại").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Để sau").assertHeightIsAtLeast(48.dp).performClick()
    }

    @Test
    fun topicsScreenHandlesOfflineBannerEqualGridAndDarkScaling() {
        val travel = LearningTopic("travel", "Du lịch")
        val longCustom = LearningTopic("custom_long_topic", "Giao tiếp công sở và thuyết trình nâng cao")
        val daily = LearningTopic("daily", "Sinh hoạt")
        var catalog by mutableStateOf<List<LearningTopic>?>(emptyList())
        var failed by mutableStateOf(true)
        var legacyClicks by mutableIntStateOf(0)
        var retryClicks by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        TopicsContent(
                            catalog = catalog,
                            loading = false,
                            failed = failed,
                            interests = listOf("travel", "custom_long_topic"),
                            onRetry = { retryClicks++ },
                            onLegacyDecks = { legacyClicks++ },
                            open = {},
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Chưa tải được chủ đề.").assertIsDisplayed()
        compose.onNodeWithText("Mở bộ từ").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, legacyClicks)

        // Cached catalog + offline banner at top + 2-column grid with equal row heights.
        catalog = listOf(travel, longCustom, daily)
        failed = true
        compose.onNodeWithText("3 chủ đề").assertIsDisplayed()
        compose.onNodeWithTag("topics_offline_banner").assertIsDisplayed()
        compose.onNodeWithText("Theo sở thích của bạn").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Chủ đề khác").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        val bannerBounds = compose.onNodeWithTag("topics_offline_banner").fetchSemanticsNode().boundsInRoot
        val tile1 = compose.onNodeWithTag("topic_travel").fetchSemanticsNode().boundsInRoot
        val tile2 = compose.onNodeWithTag("topic_custom_long_topic").fetchSemanticsNode().boundsInRoot
        assertTrue("Offline banner should sit above topic tiles", bannerBounds.bottom <= tile1.top)
        assertTrue(
            "2-column favorite tiles should have equal height (got ${tile1.height} vs ${tile2.height})",
            abs(tile1.height - tile2.height) <= 2f,
        )

        compose.onNodeWithText("Thử lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun topicDetailScreenShowsTopErrorsProgressAndAccessibleButtons() {
        val topic = LearningTopic("food", "Ẩm thực")
        val words = sampleWords(2)
        val lesson = TopicLesson(
            releaseId = "r1",
            level = "A2",
            words = words,
            learnedMeaningIds = setOf("m1", "m2"),
            total = 2,
        )
        var displayed by mutableStateOf<TopicLesson?>(null)
        var exhausted by mutableStateOf(false)
        var failure by mutableStateOf<String?>("Chưa tải được từ gợi ý.")
        var actionError by mutableStateOf<String?>(null)
        var audioError by mutableStateOf<String?>(null)
        var checkMoreCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        TopicDetailContent(
                            topic = topic,
                            displayed = displayed,
                            loading = false,
                            busy = false,
                            requesting = false,
                            exhausted = exhausted,
                            failure = failure,
                            actionError = actionError,
                            studyError = null,
                            audioError = audioError,
                            onBack = {},
                            onRetry = {},
                            onStudyMore = { checkMoreCalls++ },
                            onWord = {},
                            onPlay = {},
                            study = { _, _ -> },
                        )
                    }
                }
            }
        }

        // Initial load error below Hero.
        compose.onNodeWithText("Chưa tải được từ gợi ý.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").assertHeightIsAtLeast(48.dp)

        // canReview state with non-overlapping banner + accessible actions + top errors.
        displayed = lesson
        exhausted = true
        failure = null
        actionError = "Chưa tải được từ mới."
        audioError = "Không phát được âm thanh."

        compose.onNodeWithText("Trình độ A2").assertIsDisplayed()
        compose.onNodeWithText("2/2 từ đã học").assertIsDisplayed()
        compose.onNodeWithTag("start_topic").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("topic_check_more_banner").assertIsDisplayed()
        val msgBounds = compose.onNodeWithText("Bạn đã học hết các từ phù hợp hiện có.").fetchSemanticsNode().boundsInRoot
        val checkBtnBounds = compose.onNodeWithText("Kiểm tra từ mới").fetchSemanticsNode().boundsInRoot
        assertTrue("Banner text and action button must not overlap", msgBounds.bottom <= checkBtnBounds.top)
        compose.onNodeWithText("Kiểm tra từ mới").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, checkMoreCalls)

        compose.onNodeWithTag("topic_audio_error").assertIsDisplayed()
        compose.onNodeWithText("Chưa tải được từ mới.").assertIsDisplayed()
        compose.onNodeWithTag("topic_detail_list").performScrollToNode(hasTestTag("word_w1"))
        compose.onNodeWithTag("word_w1").assertIsDisplayed()
        compose.onNodeWithTag("play_word_w1").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("study_from_word_w1").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        // Secondary "Ôn lại từ đã học" OutlineButton when unlearned words still exist.
        displayed = lesson.copy(learnedMeaningIds = setOf("m1"))
        exhausted = false
        compose.onNodeWithTag("review_topic_learned").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
    }
}
