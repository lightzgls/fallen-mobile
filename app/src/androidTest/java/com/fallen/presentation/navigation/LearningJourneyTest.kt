package com.fallen.presentation.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.core.errors.LearningException
import com.fallen.data.sample.DemoLearningStore
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.testDictionary

@RunWith(AndroidJUnit4::class)
class LearningJourneyTest {
    @get:Rule val compose = createComposeRule()
    private val history = object : HistoryStore {
        val words = mutableMapOf<String, Word>()
        override suspend fun list(owner: String) = words.values.toList()
        override suspend fun record(owner: String, word: Word) { words[word.id] = word }
        override suspend fun clear(owner: String) { words.clear() }
    }
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {}
        override fun stop() {}
        override fun close() {}
    }
    private fun start(dark: Boolean = false) {
        val store = DemoLearningStore()
        compose.setContent { FallenTheme(darkTheme = dark) { LearningApp(store, testDictionary, history, speech, "journey-test") } }
    }
    private fun awaitTag(tag: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = File(context.getExternalFilesDir(null), "$name.png")
        output.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun lookupSaveAndBrowseVocabulary() {
        start()
        compose.onNodeWithTag("nav_dictionary").performClick()
        compose.onNodeWithTag("search_input").performTextInput("reservation")
        awaitTag("word_reservation")
        compose.onNodeWithTag("word_reservation").performClick()
        awaitTag("save_word")
        screenshot("dictionary-detail")
        compose.onNodeWithTag("save_word").performClick()
        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("reservation").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("reservation").assertIsDisplayed()
        screenshot("new-library")
    }
    @Test fun deckGridOpensAndStartsLearning() = deckJourney(false)
    @Test fun deckLearningWorksInDarkTheme() = deckJourney(true)

    private fun deckJourney(dark: Boolean) {
        start(dark)
        compose.onNodeWithTag("nav_home").performClick()
        screenshot(if (dark) "new-start-dark" else "new-start")
        compose.onNodeWithTag("nav_decks").performClick()
        awaitTag("deck_travel")
        screenshot(if (dark) "new-decks-dark" else "new-decks")
        compose.onNodeWithTag("deck_travel").performClick()
        awaitTag("start_study")
        screenshot(if (dark) "new-deck-dark" else "new-deck")
        compose.onNodeWithTag("start_study").performClick()
        awaitTag("study_card")
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        screenshot(if (dark) "new-study-dark" else "new-study")
        compose.onNodeWithTag("flip_card").performClick()
        compose.onNodeWithTag("rate_remembered").assertIsEnabled().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("reservation", substring = false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        awaitTag("results_done")
        screenshot(if (dark) "new-results-dark" else "new-results")
    }
    @Test fun srsRequiresFlipAndStopsWithServerShapedResult() {
        start()
        compose.onNodeWithTag("nav_vocabulary").performClick()
        val review = compose.onNodeWithText("Bắt đầu ôn")
        compose.waitUntil(15_000) {
            runCatching { review.assertIsEnabled() }.isSuccess
        }
        review.performClick()
        awaitTag("review_start")
        compose.onNodeWithTag("review_start").performClick()
        awaitTag("study_card")
        screenshot("srs-front")
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        compose.onNodeWithTag("flip_card").performClick()
        screenshot("srs-back")
        val remember = compose.onNodeWithTag("rate_remembered")
        compose.waitUntil(15_000) {
            runCatching { remember.assertIsEnabled() }.isSuccess
        }
        remember.performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        awaitTag("results_done")
        compose.onNodeWithTag("review_practice").assertDoesNotExist()
        compose.onNodeWithTag("result_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("0")
        compose.onAllNodesWithTag("nav_vocabulary").assertCountEquals(0)
    }
}
