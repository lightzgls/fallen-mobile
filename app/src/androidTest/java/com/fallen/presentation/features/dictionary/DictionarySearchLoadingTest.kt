package com.fallen.presentation.features.dictionary

import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.dictionary.DictionaryViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import com.fallen.testing.testSavedWords

class DictionarySearchLoadingTest {
    @Test fun supersededQuickLookupDoesNotReplaceTheWordOrWriteHistory() = runBlocking {
        val oldWord = Word("old", 1, "old")
        val newWord = Word("new", 1, "new")
        val oldStarted = CompletableDeferred<Unit>()
        val releaseOld = CompletableDeferred<Unit>()
        val oldReturned = CompletableDeferred<Unit>()
        val recorded = CompletableDeferred<Word>()
        val writes = mutableListOf<Word>()
        val recordedQueries = mutableListOf<String>()
        val dictionary = object : DictionaryReader {
            override suspend fun word(id: String): Word? = null
            override suspend fun search(query: String): List<Word> {
                if (query == "new") return listOf(newWord)
                return withContext(NonCancellable) {
                    oldStarted.complete(Unit)
                    withTimeout(5_000) { releaseOld.await() }
                    oldReturned.complete(Unit)
                    listOf(oldWord)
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
            DictionaryViewModel(dictionary, history, speech, "quick-test", initialQuery = "old", quick = true,
                savedWords = testSavedWords(DemoLearningStore(), "quick-test"))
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
