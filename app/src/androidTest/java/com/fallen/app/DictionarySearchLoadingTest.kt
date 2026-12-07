package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordPage
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.store.LearningStore
import com.fallen.presentation.features.learning.LearningViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DictionarySearchLoadingTest {
    @Test fun slowNextPageStopsLoadingAndKeepsItsResultsAndRetryCursor() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = Word("happy", 1, "happy")
        val store = object : LearningStore by DemoLearningStore() {
            override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage {
                if (cursor != null) awaitCancellation()
                return WordPage(listOf(first), "next-page", "test-release")
            }
        }
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        val model = withContext(Dispatchers.Main) {
            LearningViewModel(store, LearningGraph.get(context).history, speech, "search-test", initialQuery = null, quick = false)
                .also { it.setQuery("h") }
        }
        withTimeout(5_000) { model.state.first { it.searchCursor != null && !it.searching } }
        withContext(Dispatchers.Main) { model.moreSearch() }
        val finished = withTimeout(12_000) { model.state.first { !it.searching && it.error != null } }
        assertEquals(listOf(first), finished.searchItems)
        assertEquals("next-page", finished.searchCursor)
        assertNotNull(finished.error)
    }
}
