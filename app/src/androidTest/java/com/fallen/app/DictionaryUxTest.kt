package com.fallen.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RelatedWordGroup
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.presentation.features.dictionary.DetailContent
import com.fallen.presentation.features.dictionary.LocalDetailContent
import com.fallen.presentation.features.dictionary.QuickLearningContent
import com.fallen.presentation.features.dictionary.SearchContent
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DictionaryUxTest {
    @get:Rule val compose = createComposeRule()

    private fun assertNoClickableDescendants(node: SemanticsNode) {
        for (child in node.children) {
            assertFalse(
                "Expected no nested clickable descendant, found ${child.config}",
                child.config.contains(SemanticsActions.OnClick),
            )
            assertNoClickableDescendants(child)
        }
    }

    @Test
    fun searchScreenShowsExactMatchWithInlineAudioAndAllStates() {
        val exact = LocalDictionaryEntry(
            direction = DictionaryDirection.ENGLISH_VIETNAMESE,
            headword = "sprint",
            phonetic = "/sprɪnt/",
            shortMeaning = "chạy nước rút",
        )
        val other = LocalDictionaryEntry(
            direction = DictionaryDirection.ENGLISH_VIETNAMESE,
            headword = "sprinter",
            phonetic = "/ˈsprɪntər/",
            shortMeaning = "vận động viên chạy nước rút",
        )
        var uiState by mutableStateOf(LearningUiState(query = "", historyLoaded = true))
        val spoken = mutableListOf<String>()
        val opened = mutableListOf<String>()

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        SearchContent(
                            uiState = uiState,
                            onQueryChange = { uiState = uiState.copy(query = it) },
                            onClearHistory = {},
                            onOpenLocal = { opened += it.headword },
                            onOpenWord = {},
                            onSpeak = { word, _ -> spoken += word.spelling },
                            onMoreSearch = {},
                            onRetry = {},
                        )
                    }
                }
            }
        }

        // Empty history state.
        compose.onNodeWithText("Tra cứu").assertIsDisplayed()
        compose.onNodeWithText("Chưa có từ đã tra").assertIsDisplayed()

        // Empty search results with Clear CTA >= 48dp.
        uiState = LearningUiState(query = "zzzz", searching = false)
        compose.onNodeWithText("Không tìm thấy từ").assertIsDisplayed()
        compose.onNodeWithTag("search_clear").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Xóa từ khóa").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals("", uiState.query)

        // Exact match card with sibling inline audio button (zero nested clickables) + top audio error.
        uiState = LearningUiState(
            query = "sprint",
            localSearchItems = listOf(other, exact),
            audioError = "Chưa phát được âm thanh.",
        )
        compose.onNodeWithTag("search_audio_error").assertIsDisplayed()
        compose.onNodeWithText("Khớp chính xác").assertIsDisplayed()
        compose.onNodeWithText("Kết quả khác").assertIsDisplayed()
        val exactTag = "local_${exact.key}"
        val errBounds = compose.onNodeWithTag("search_audio_error").fetchSemanticsNode().boundsInRoot
        val exactBounds = compose.onNodeWithTag(exactTag).fetchSemanticsNode().boundsInRoot
        assertTrue("Audio error should appear above ExactSearchCard", errBounds.bottom <= exactBounds.top)
        assertNoClickableDescendants(compose.onNodeWithTag(exactTag).fetchSemanticsNode())

        compose.onNodeWithTag("audio_$exactTag")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf("sprint"), spoken)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun detailScreenShowsTopNoticesScrollableTabsAndClickableRelatedTerms() {
        val word = Word(
            id = "sprint",
            version = 1,
            spelling = "sprint",
            phonetic = "/sprɪnt/",
            meanings = listOf(Meaning("m1", "verb", "chạy nước rút")),
            related = mapOf(
                ConnectionType.SYNONYM to listOf(RelatedWordGroup("", "dash, race")),
                ConnectionType.ANTONYM to listOf(RelatedWordGroup("", "stroll")),
                ConnectionType.COLLOCATION to listOf(RelatedWordGroup("", "final sprint")),
                ConnectionType.WORD_FAMILY to listOf(RelatedWordGroup("", "sprinter")),
            ),
            references = listOf("run fast"),
        )
        val lookups = mutableListOf<String>()
        var showLocal by mutableStateOf(false)
        val viEntry = LocalDictionaryEntry(
            direction = DictionaryDirection.VIETNAMESE_ENGLISH,
            headword = "bàn",
            shortMeaning = "table",
        )

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        if (!showLocal) {
                            DetailContent(
                                uiState = LearningUiState(
                                    word = word,
                                    notice = "Đã lưu sprint",
                                    audioError = "Lỗi âm thanh.",
                                ),
                                onBack = {},
                                onReport = {},
                                onSaveWord = {},
                                onSpeak = { _, _, _ -> },
                                onSelectRelation = {},
                                onOpenConnection = {},
                                onRetryWord = {},
                                onLookupTerm = { lookups += it },
                            )
                        } else {
                            LocalDetailContent(
                                entry = viEntry,
                                uiState = LearningUiState(localEntry = viEntry),
                                onBack = {},
                                onSaveLocal = {},
                                onSpeak = { _, _, _ -> },
                                onLookupTerm = { lookups += it },
                            )
                        }
                    }
                }
            }
        }

        // Notice appears above meanings without scrolling.
        compose.onNodeWithTag("detail_notice").assertIsDisplayed()
        compose.onNodeWithTag("detail_audio_error").assertIsDisplayed()
        val noticeBounds = compose.onNodeWithTag("detail_notice").fetchSemanticsNode().boundsInRoot
        val meaningBounds = compose.onNodeWithText("Nghĩa của từ").fetchSemanticsNode().boundsInRoot
        assertTrue("Notice should appear above meanings section", noticeBounds.bottom <= meaningBounds.top)

        compose.onNodeWithTag("play_pronunciation_uk").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("play_pronunciation_us").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("play_pronunciation_slow").assertHeightIsAtLeast(48.dp)

        // Clickable reference and related chip both trigger lookup and meet 48dp height.
        compose.onNodeWithText("run fast").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("dash").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("run fast", "dash"), lookups)

        // LocalDetailContent displays Vietnamese-English direction badge.
        showLocal = true
        compose.onNodeWithText("Việt–Anh").assertIsDisplayed()
    }

    @Test
    fun quickPopupPronunciationButtonsMeetTouchTargetAndShowBanners() {
        val entry = LocalDictionaryEntry(
            direction = DictionaryDirection.ENGLISH_VIETNAMESE,
            headword = "sprint",
            phonetic = "/sprɪnt/",
            shortMeaning = "chạy nước rút",
        )
        val requests = mutableListOf<Pair<Boolean, Boolean>>()

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    QuickLearningContent(
                        uiState = LearningUiState(
                            query = "sprints",
                            localEntry = entry,
                            quickMatchedForm = true,
                            audioError = "Chưa tải được giọng đọc.",
                            notice = "Đã lưu sprint",
                        ),
                        onClose = {},
                        onQueryChange = {},
                        onSaveLocal = {},
                        onSaveWord = {},
                        onOpenWord = {},
                        onSpeak = { _, british, slow -> requests += british to slow },
                    )
                }
            }
        }

        compose.onNodeWithTag("quick_audio_uk").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("quick_audio_us").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("quick_slow").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("save_local_word").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("detail_audio_error").assertIsDisplayed()
        compose.onNodeWithTag("quick_notice").assertIsDisplayed()

        compose.onNodeWithTag("quick_slow").performClick().assertIsSelected()
        compose.onNodeWithTag("quick_audio_us").performClick()
        assertEquals(listOf(false to true), requests)
    }
}
