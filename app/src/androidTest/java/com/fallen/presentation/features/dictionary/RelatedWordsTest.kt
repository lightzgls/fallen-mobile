package com.fallen.presentation.features.dictionary

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RelatedWordGroup
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import org.junit.Rule
import org.junit.Test

class RelatedWordsTest {
    @get:Rule val compose = createComposeRule()

    private val words = listOf(
        Word("happy", 1, "happy", meanings = listOf(Meaning("m1", "adjective", "hạnh phúc")),
            related = mapOf(ConnectionType.ANTONYM to listOf(RelatedWordGroup("", "sad")))),
        Word("sad", 1, "sad", meanings = listOf(Meaning("m2", "adjective", "buồn bã"))),
    )
    private val dictionary = object : DictionaryReader {
        override suspend fun search(query: String) = words.filter { it.spelling.startsWith(query.lowercase()) }
        override suspend fun suggest(query: String) = words.take(1).filter { query == "hapy" }
        override suspend fun word(id: String) = words.find { it.id == id }
    }
    private val history = object : HistoryStore {
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun aMisspeltWordLeadsToItsEntryAndARelatedWordAndBack() {
        compose.setContent { FallenTheme { LearningApp(DemoLearningStore(), dictionary, history, speech, "related-test") } }
        compose.onNodeWithTag("nav_dictionary").performClick()
        compose.onNodeWithTag("search_input").performTextInput("hapy")
        awaitText("Không có từ này. Có phải bạn muốn tìm:")
        compose.onNodeWithTag("word_happy").performClick()
        awaitText("hạnh phúc")

        compose.onNodeWithText("sad").performScrollTo().performClick()
        awaitText("buồn bã")
        compose.onNodeWithText("Từ liên quan").assertDoesNotExist()

        compose.onNodeWithContentDescription("Quay lại").performClick()
        awaitText("hạnh phúc")
        compose.onNodeWithText("buồn bã").assertDoesNotExist()
    }

    private fun awaitText(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
}
