package com.fallen.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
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
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.core.errors.LearningException
import com.fallen.data.store.DemoLearningStore
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme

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
        compose.setContent { FallenTheme(darkTheme = dark) { LearningApp(store, history, speech, "journey-test") } }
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
        compose.onNodeWithTag("search_input").performTextInput("reservation")
        awaitTag("word_reservation")
        compose.onNodeWithText("Khớp chính xác").assertIsDisplayed()
        compose.onNodeWithTag("word_reservation").performClick()
        awaitTag("save_word")
        screenshot("dictionary-detail")
        compose.onNodeWithTag("save_word").performClick()
        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("reservation").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("reservation").assertIsDisplayed()
        screenshot("new-library")
    }

    @Test fun emptyVocabularyOffersLookupAsThePrimaryAction() {
        val dark = mutableStateOf(false)
        val store = object : LearningStore by DemoLearningStore() {
            override suspend fun saved(cursor: String?) = SavedPage(emptyList())
            override suspend fun savedCount() = 0
        }
        compose.setContent {
            FallenTheme(darkTheme = dark.value) { LearningApp(store, history, speech, "empty-vocabulary") }
        }
        compose.onNodeWithTag("nav_vocabulary").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Lưu từ đầu tiên").assertIsDisplayed()
        compose.onNodeWithTag("study_saved").assertDoesNotExist()
        screenshot("saved-empty-light")
        compose.runOnIdle { dark.value = true }
        screenshot("saved-empty-dark")
        compose.onNodeWithText("Tra cứu từ").performClick()
        compose.onNodeWithTag("search_input").assertIsDisplayed()
    }

    @Test fun deckGridOpensAndStartsLearning() = deckJourney(false)
    @Test fun deckLearningWorksInDarkTheme() = deckJourney(true)

    private fun deckJourney(dark: Boolean) {
        start(dark)
        val appearance = if (dark) "dark" else "light"
        compose.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        screenshot(if (dark) "new-start-dark" else "new-start")
        compose.onNodeWithTag("nav_decks").performSemanticsAction(SemanticsActions.OnClick)
        awaitTag("deck_travel")
        screenshot("deck-library-$appearance")
        compose.onNodeWithTag("deck_travel").performSemanticsAction(SemanticsActions.OnClick)
        awaitTag("start_study")
        compose.onNodeWithText("Học từ đầu").assertIsEnabled().assertIsDisplayed()
        screenshot("deck-detail-$appearance")
        compose.onNodeWithTag("start_study").performSemanticsAction(SemanticsActions.OnClick)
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

        compose.onNodeWithTag("results_done").performClick()
        compose.onNodeWithTag("nav_decks").performSemanticsAction(SemanticsActions.OnClick)
        awaitTag("deck_travel")
        compose.onNodeWithTag("deck_travel").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Học tiếp").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Học tiếp").assertIsEnabled().assertIsDisplayed()
        screenshot("deck-resume-$appearance")
        compose.onNodeWithText("bank").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Học tiếp").assertIsDisplayed()
        compose.onNodeWithTag("start_study").performSemanticsAction(SemanticsActions.OnClick)
        awaitTag("study_card")
        compose.onNodeWithText("reservation").assertIsDisplayed()
    }
    @Test fun srsRequiresFlipAndStopsWithServerShapedResult() {
        start()
        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.onNodeWithText("Ôn từ đến hạn").performClick()
        awaitTag("review_start")
        compose.onNodeWithTag("review_start").performClick()
        awaitTag("study_card")
        screenshot("srs-front")
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        compose.onNodeWithTag("flip_card").performClick()
        screenshot("srs-back")
        compose.onNodeWithTag("rate_remembered").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        awaitTag("results_done")
        compose.onNodeWithTag("result_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("0")
        compose.onNodeWithTag("result_unrated").assertTextEquals("2")
        compose.onNodeWithText("Đã dừng buổi học").assertIsDisplayed()
        compose.onAllNodesWithTag("nav_vocabulary").assertCountEquals(0)
    }
}
