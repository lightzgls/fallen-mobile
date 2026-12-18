package com.fallen.app

import com.fallen.data.local.PreferencesFile
import com.fallen.app.di.AppConnectedFeatures
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.store.GuestLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.data.game.LocalGameRepository
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Exercises real public emulator APIs with no Firebase user. Storage is isolated from the demo learner. */
class GuestUiJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun guestCanStudyAndOpenGamesWithoutChatShortcut() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        graph.auth().signOut()
        val owner = "ui-guest-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val store = GuestLearningStore(context, graph.firebase(), local)
        val deck = runBlocking { store.decks().first() }
        val signIns = AtomicInteger()
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(store, graph.history, speech, "guest", localLearningStore = local,
                    connected = AppConnectedFeatures(
                        context, graph.firebase(), "guest", graph.learnerProfiles,
                        guestGames = LocalGameRepository(context, store, "ui-$owner"),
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
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("home_choose_practice").performScrollTo().performClick()
        compose.onNodeWithTag("home_chat").assertDoesNotExist()
        compose.onNodeWithTag("practice_sheet_close").performClick()
        compose.onNodeWithText("Hội thoại").assertDoesNotExist()
        compose.onNodeWithTag("nav_home").assertIsDisplayed()
        assertEquals(0, signIns.get())
        runBlocking { LocalLearningDatabase(context).removeOwner(owner) }
        PreferencesFile.get(context, "ui-$owner").edit { clear() }
    }

    private fun awaitTag(tag: String) {
        try { compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() } }
        catch (failure: Throwable) { throw AssertionError("Missing $tag\n${compose.onRoot().printToString()}", failure) }
    }
    private fun awaitEnabled(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) }
    }
}
