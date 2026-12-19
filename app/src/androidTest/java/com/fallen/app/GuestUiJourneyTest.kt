package com.fallen.app

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithText
import com.fallen.data.store.TopicStore
import com.fallen.data.UnreachableBackend
import com.fallen.app.di.AppPracticeFeatures
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.learner.DeckDownloads
import com.fallen.data.learner.DeviceLearningStore
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** A guest's path through decks and games. The decks come from the sample data, as if downloaded earlier. */
class GuestUiJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun guestCanStudyAndOpenGames() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        graph.auth().signOut()
        val owner = "ui-guest-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val store = DeviceLearningStore(context, DemoDecks(DemoLearningStore()), local)
        val deck = runBlocking { store.refreshDecks().first() }
        val signIns = AtomicInteger()
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(store, graph.dictionary, graph.history, speech, "guest", localLearningStore = local,
                    practice = AppPracticeFeatures(
                        context, owner, store, TopicStore(UnreachableBackend(), owner, local, graph.topicContent),
                        graph.learnerProfiles, graph.dictionary, graph.topicContent, graph.stats(owner),
                    ),
                    onSignIn = { signIns.incrementAndGet() })
            }
        }
        compose.onNodeWithTag("nav_home").assertIsDisplayed()
        compose.onNodeWithTag("nav_decks").performClick()
        awaitTag("deck_${deck.id}")
        compose.onNodeWithTag("deck_${deck.id}").performScrollTo().performClick()
        awaitTag("start_study")
        awaitEnabled("start_study")
        compose.onNodeWithTag("start_study").performScrollTo().performClick()
        awaitTag("flip_card")
        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled("rate_not_remembered")
        compose.onNodeWithTag("rate_not_remembered").performClick()
        compose.waitUntil(10_000) { runBlocking { local.savedCount() } == 1 }
        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        awaitTag("results_done")
        compose.onNodeWithTag("results_done").performClick()
        compose.onNodeWithTag("home_choose_practice").performScrollTo().performClick()
        compose.onNodeWithTag("home_match").performScrollTo().performClick()
        compose.onNodeWithText("Nối nghĩa").assertIsDisplayed()
        // One saved word is not enough, so a topic is ready instead.
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Từ trình độ A1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Bắt đầu").assertIsEnabled().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("0 / 5 cặp").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithText("Thoát và xem tổng kết").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Chơi lại").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("home_choose_practice").performScrollTo().performClick()
        compose.onNodeWithTag("practice_sheet_close").performClick()
        compose.onNodeWithTag("nav_home").assertIsDisplayed()
        assertEquals(0, signIns.get())
        runBlocking { LocalLearningDatabase(context).removeOwner(owner) }
    }

    private class DemoDecks(private val demo: DemoLearningStore) : DeckDownloads {
        override suspend fun decks() = demo.decks()
        override suspend fun publicSource(source: StudySource) = demo.source(source)
    }

    private fun awaitTag(tag: String) {
        try { compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() } }
        catch (failure: Throwable) { throw AssertionError("Missing $tag\n${compose.onRoot().printToString()}", failure) }
    }
    private fun awaitEnabled(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) }
    }
}
