package com.fallen.presentation.features.decks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.testDictionary
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

class DeckCatalogLoadingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsCachedCatalogWhileNetworkRefreshIsStillWaiting() {
        val cached = Deck("cached", "1", "Bộ từ đã lưu")
        val updated = Deck("updated", "2", "Bộ từ mới")
        val network = CompletableDeferred<List<Deck>>()
        val store = object : LearningStore by DemoLearningStore() {
            override suspend fun decks() = listOf(cached)
            override suspend fun refreshDecks() = network.await()
        }
        val history = object : HistoryStore {
            override suspend fun list(owner: String) = emptyList<Word>()
            override suspend fun record(owner: String, word: Word) = Unit
            override suspend fun clear(owner: String) = Unit
        }
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        compose.setContent { FallenTheme { LearningApp(store, testDictionary, history, speech, "guest") } }
        compose.onNodeWithTag("nav_decks").performClick()
        awaitDeck(cached.id)
        compose.onNodeWithTag("deck_${cached.id}").assertIsDisplayed()
        network.complete(listOf(updated))
        awaitDeck(updated.id)
        compose.onNodeWithTag("deck_${updated.id}").assertIsDisplayed()
    }

    private fun awaitDeck(id: String) = compose.waitUntil(8_000) {
        compose.onAllNodesWithTag("deck_$id").fetchSemanticsNodes().isNotEmpty()
    }
}
