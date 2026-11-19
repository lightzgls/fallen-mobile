package com.fallen.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalDictionaryReader
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalDictionaryJourneyTest {
    @get:Rule val compose = createComposeRule()

    private val entry = LocalDictionaryEntry(
        direction = DictionaryDirection.ENGLISH_VIETNAMESE,
        headword = "sprint",
        phonetic = "/sprɪnt/",
        shortMeaning = "chạy nước rút",
        entryHtml = "<section><div class=\"m\">chạy nước rút</div><div class=\"e\">to sprint</div></section>",
        entryText = "chạy nước rút\nto sprint",
    )
    private val local = object : LocalDictionaryReader {
        override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> =
            if (query.equals("sprint", ignoreCase = true)) listOf(entry) else emptyList()

        override suspend fun entry(direction: DictionaryDirection, headword: String): LocalDictionaryEntry? =
            entry.takeIf { it.direction == direction && it.headword == headword }
    }
    private val history = object : HistoryStore {
        override suspend fun list(owner: String): List<Word> = emptyList()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun localLookupOpensFormattedDetailWithoutCanonicalSaveAction() {
        compose.setContent {
            FallenTheme {
                LearningApp(DemoLearningStore(), history, speech, "local-journey", localDictionary = local)
            }
        }

        compose.onNodeWithTag("search_input").performTextInput("sprint")
        val rowTag = "local_ENGLISH_VIETNAMESE:sprint"
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(rowTag).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(rowTag).performClick()

        compose.onNodeWithText("Chi tiết mục từ").assertIsDisplayed()
        compose.onNodeWithText("Nghĩa của từ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("to sprint").assertDoesNotExist()
        compose.onNodeWithTag("dictionary_examples_0").performScrollTo().performClick()
        compose.onNodeWithText("to sprint").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dictionary_examples_0").performScrollTo().performClick()
        compose.onNodeWithText("to sprint").assertDoesNotExist()
        compose.onNodeWithTag("save_word").assertDoesNotExist()
    }
}
