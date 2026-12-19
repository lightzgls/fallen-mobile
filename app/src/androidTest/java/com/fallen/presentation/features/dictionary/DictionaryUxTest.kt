package com.fallen.presentation.features.dictionary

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
import com.fallen.presentation.features.dictionary.DictionaryUiState
import com.fallen.presentation.features.dictionary.LocalDetailContent
import com.fallen.presentation.features.dictionary.QuickLearningContent
import com.fallen.presentation.features.dictionary.SearchContent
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
        val exact = Word("sprint", 1, "sprint", "/sprɪnt/", listOf(Meaning("sprint-1", "verb", "chạy nước rút")))
        val other = Word("sprinter", 1, "sprinter", "/ˈsprɪntər/", listOf(Meaning("sprinter-1", "noun", "vận động viên chạy nước rút")))
        var uiState by mutableStateOf(DictionaryUiState(query = "", historyLoaded = true))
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
                            onOpenWord = { opened += it.spelling },
                            onSpeak = { word, _ -> spoken += word.spelling },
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
        uiState = DictionaryUiState(query = "zzzz", searching = false)
        compose.onNodeWithText("Không tìm thấy từ này").assertIsDisplayed()
        compose.onNodeWithTag("search_clear").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Xóa từ khóa").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals("", uiState.query)

        // Exact match card with sibling inline audio button (zero nested clickables) + top audio error.
        uiState = DictionaryUiState(
            query = "sprint",
            searchItems = listOf(other, exact),
            audioError = "Chưa phát được âm thanh.",
        )
        compose.onNodeWithTag("search_audio_error").assertIsDisplayed()
        compose.onNodeWithText("Khớp chính xác").assertIsDisplayed()
        compose.onNodeWithText("Kết quả khác").assertIsDisplayed()
        val exactTag = "word_${exact.id}"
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
                                uiState = DictionaryUiState(
                                    word = word,
                                    notice = "Đã lưu sprint",
                                    audioError = "Lỗi âm thanh.",
                                ),
                                onBack = {},
                                onReport = {},
                                onSaveWord = {},
                                onSpeak = { _, _, _ -> },
                                onRetryWord = {},
                                onLookupTerm = { lookups += it },
                            )
                        } else {
                            LocalDetailContent(
                                entry = viEntry,
                                uiState = DictionaryUiState(localEntry = viEntry),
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
    fun relatedWordsShowOnlyTheKindsThatHaveTerms() {
        val synonyms = ConnectionType.SYNONYM to listOf(RelatedWordGroup("adjective", "content, cheerful"))
        val plain = Word("happy", 1, "happy", meanings = listOf(Meaning("m1", "adjective", "vui")))
        var word by mutableStateOf(plain.copy(related = mapOf(
            synonyms,
            ConnectionType.ANTONYM to listOf(RelatedWordGroup("", "sad")),
            ConnectionType.WORD_FAMILY to listOf(RelatedWordGroup("noun", "happiness"), RelatedWordGroup("adverb", "happily")),
        )))
        compose.setContent {
            FallenTheme {
                Column(Modifier.fillMaxSize()) {
                    DetailContent(
                        uiState = DictionaryUiState(word = word), onBack = {}, onReport = {}, onSaveWord = {},
                        onSpeak = { _, _, _ -> }, onRetryWord = {}, onLookupTerm = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("relation_SYNONYM").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("relation_ANTONYM").assertExists()
        compose.onNodeWithTag("relation_COLLOCATION").assertDoesNotExist()
        compose.onNodeWithTag("relation_WORD_FAMILY").performClick()
        compose.onNodeWithText("Danh từ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("happiness").assertExists()
        compose.onNodeWithText("happily").assertExists()

        word = plain.copy(id = "glad", related = mapOf(synonyms))
        compose.onNodeWithText("cheerful").assertExists()
        compose.onNodeWithTag("relation_ANTONYM").assertDoesNotExist()
        compose.onNodeWithTag("relation_WORD_FAMILY").assertDoesNotExist()

        word = plain.copy(id = "plain")
        compose.onNodeWithTag("relation_SYNONYM").assertDoesNotExist()
        compose.onNodeWithText("Từ liên quan").assertDoesNotExist()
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
                        uiState = DictionaryUiState(
                            query = "sprints",
                            localEntry = entry,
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
