package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordPage
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.LearningStore
import com.fallen.presentation.features.dictionary.DictionaryViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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
                if (cursor != null) {
                    assertEquals("next-page", cursor)
                    assertEquals("test-release", releaseId)
                    awaitCancellation()
                }
                return WordPage(listOf(first), "next-page", "test-release")
            }
        }
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        val model = withContext(Dispatchers.Main) {
            DictionaryViewModel(store, LearningGraph.get(context).history, speech, "search-test", initialQuery = null, quick = false,
                savedWords = testSavedWords(store, "search-test"))
                .also { it.setQuery("h") }
        }
        withTimeout(5_000) { model.state.first { it.searchCursor != null && !it.searching } }
        withContext(Dispatchers.Main) { model.moreSearch() }
        val finished = withTimeout(12_000) { model.state.first { !it.searching && it.error != null } }
        assertEquals(listOf(first), finished.searchItems)
        assertEquals("next-page", finished.searchCursor)
        assertNotNull(finished.error)
    }

    @Test fun supersededQuickLookupDoesNotReplaceTheWordOrWriteHistory() = runBlocking {
        val oldWord = Word("old", 1, "old")
        val newWord = Word("new", 1, "new")
        val oldStarted = CompletableDeferred<Unit>()
        val releaseOld = CompletableDeferred<Unit>()
        val oldReturned = CompletableDeferred<Unit>()
        val recorded = CompletableDeferred<Word>()
        val writes = mutableListOf<Word>()
        val recordedQueries = mutableListOf<String>()
        val store = object : LearningStore by DemoLearningStore() {
            override suspend fun quickLookup(query: String): WordPage {
                if (query == "new") return WordPage(listOf(newWord))
                return withContext(NonCancellable) {
                    oldStarted.complete(Unit)
                    withTimeout(5_000) { releaseOld.await() }
                    oldReturned.complete(Unit)
                    WordPage(listOf(oldWord))
                }
            }
        }
        val history = object : HistoryStore {
            override suspend fun record(owner: String, word: Word) {
                writes += word
                recorded.complete(word)
            }
            override suspend fun recordQuery(owner: String, query: String) {
                recordedQueries += query
            }
            override suspend fun list(owner: String) = writes.toList()
            override suspend fun clear(owner: String) = Unit
        }
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        val model = withContext(Dispatchers.Main) {
            DictionaryViewModel(store, history, speech, "quick-test", initialQuery = "old", quick = true,
                savedWords = testSavedWords(store, "quick-test"))
        }
        try {
            withTimeout(5_000) { oldStarted.await() }
            withContext(Dispatchers.Main) { model.setQuery("new") }
            assertEquals(newWord, withTimeout(5_000) { recorded.await() })
            releaseOld.complete(Unit)
            withTimeout(5_000) { oldReturned.await() }
            withContext(Dispatchers.Main) {
                assertEquals(newWord, model.state.value.word)
                assertEquals(listOf(newWord), writes)
                assertEquals(listOf("new"), recordedQueries)
            }
        } finally {
            releaseOld.complete(Unit)
        }
    }
}
