package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalDictionaryReader
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import java.text.Normalizer
import org.junit.Assert.assertTrue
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

    @Test fun searchResultsDistinguishExactSpellingsInBothDirections() {
        val dark = mutableStateOf(false)
        val englishBan = LocalDictionaryEntry(DictionaryDirection.ENGLISH_VIETNAMESE, "ban", "/bæn/", "cấm")
        val vietnameseBan = LocalDictionaryEntry(DictionaryDirection.VIETNAMESE_ENGLISH, "ban", shortMeaning = "committee")
        val table = LocalDictionaryEntry(DictionaryDirection.VIETNAMESE_ENGLISH, "bàn", shortMeaning = "table")
        val sprinter = entry.copy(headword = "sprinter", phonetic = "", shortMeaning = "vận động viên chạy nước rút")
        val diningTable = table.copy(headword = "bàn ăn", shortMeaning = "dining table")
        val results = listOf(sprinter, entry, vietnameseBan, table, diningTable, englishBan)
        val dictionary = object : LocalDictionaryReader {
            override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> =
                when (Normalizer.normalize(query, Normalizer.Form.NFC).lowercase()) {
                    "sprint", "sprin" -> listOf(sprinter, entry)
                    "bàn" -> listOf(diningTable, vietnameseBan, table)
                    "ban" -> listOf(vietnameseBan, englishBan)
                    else -> emptyList()
                }

            override suspend fun entry(direction: DictionaryDirection, headword: String) =
                results.firstOrNull { it.direction == direction && it.headword == headword }
        }
        val store = DemoLearningStore()
        compose.setContent {
            FallenTheme(darkTheme = dark.value) {
                LearningApp(store, history, speech, "search-results", localDictionary = dictionary)
            }
        }

        fun search(query: String, result: LocalDictionaryEntry) {
            val input = compose.onNodeWithTag("search_input")
            input.performTextReplacement(query)
            input.performImeAction()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("local_${result.key}").fetchSemanticsNodes().isNotEmpty()
            }
        }
        fun assertAbove(first: LocalDictionaryEntry, second: LocalDictionaryEntry) {
            val firstBounds = compose.onNodeWithTag("local_${first.key}").fetchSemanticsNode().boundsInRoot
            val secondBounds = compose.onNodeWithTag("local_${second.key}").fetchSemanticsNode().boundsInRoot
            assertTrue(firstBounds.top < secondBounds.top)
        }

        search("sprint", entry)
        compose.onNodeWithText("Khớp chính xác").assertIsDisplayed()
        compose.onNodeWithText("/sprɪnt/").assertIsDisplayed()
        assertAbove(entry, sprinter)
        screenshot("search-exact-en-light")
        compose.runOnIdle { dark.value = true }
        screenshot("search-exact-en-dark")

        search("BA\u0300N", table)
        compose.onNodeWithText("Khớp chính xác").assertIsDisplayed()
        compose.onNodeWithText("Kết quả khác").assertIsDisplayed()
        assertAbove(table, vietnameseBan)
        assertAbove(table, diningTable)
        screenshot("search-exact-vi-dark")
        compose.runOnIdle { dark.value = false }
        screenshot("search-exact-vi-light")

        search("sprin", sprinter)
        compose.onNodeWithText("Khớp chính xác").assertDoesNotExist()
        assertAbove(sprinter, entry)

        search("ban", englishBan)
        compose.onNodeWithTag("local_${vietnameseBan.key}").assertIsDisplayed()
        compose.onNodeWithText("Anh–Việt", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Việt–Anh").assertIsDisplayed()
        compose.onNodeWithText("Kết quả khác").assertDoesNotExist()
        screenshot("search-exact-homographs")
        compose.onNodeWithTag("local_${vietnameseBan.key}").performClick()
        compose.onNodeWithText("Việt–Anh").assertIsDisplayed()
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

        compose.onNodeWithText("Từ điển").assertIsDisplayed()
        compose.onNodeWithText("Nghĩa của từ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("to sprint").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dictionary_examples_0").assertDoesNotExist()
        compose.onNodeWithTag("save_word").assertDoesNotExist()
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
