package com.fallen.presentation.features.learning

import com.fallen.core.errors.LearningException
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordPage
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.PublishedDictionary
import com.fallen.domain.store.LearningStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DictionaryLookupTest {
    private val savedWord = Word("cached", 2, "cache", meanings = listOf(Meaning("m", "noun", "bộ nhớ")),
        releaseId = "saved-release")
    private val remoteWord = Word("remote", 1, "remote", releaseId = "remote-release")
    private val history = object : HistoryStore {
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun clear(owner: String) = Unit
    }

    @Test fun quickLookupUsesTheRemotePageAndPreservesAlternatives() = runBlocking {
        val page = WordPage(listOf(remoteWord, savedWord), "cursor", "remote-release")
        val calls = mutableListOf<String>()
        val remote = object : LearningStore by DemoLearningStore() {
            override suspend fun quickLookup(query: String): WordPage {
                calls += query
                return page
            }

            override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage =
                error("Quick lookup must use its single request")

            override suspend fun word(id: String, releaseId: String?): Word =
                error("The quick lookup result already includes the word")
        }
        val lookup = lookup(remote) { error("A successful remote lookup must not need the published cache") }

        assertEquals(DictionaryLookup.Results.Canonical(page), lookup.search("remote", quick = true))
        assertEquals(listOf("remote"), calls)
    }

    @Test fun publishedSearchCoversOnlyTemporaryFailures() = runBlocking {
        var code = "UNAVAILABLE"
        var cached = listOf(savedWord)
        val remote = object : LearningStore by DemoLearningStore() {
            override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage =
                throw LearningException(code)
        }
        val lookup = lookup(remote) { cached }

        assertEquals(DictionaryLookup.Results.Canonical(WordPage(cached)), lookup.search("cache", quick = false))
        cached = emptyList()
        assertEquals("UNAVAILABLE", searchFailure(lookup))
        cached = listOf(savedWord)
        for (error in listOf("RELEASE_UNAVAILABLE", "INVALID_RESPONSE", "PERMISSION_DENIED")) {
            code = error
            assertEquals(error, searchFailure(lookup))
        }
    }

    @Test fun savedDetailsKeepARetiredSnapshotWhilePinnedDetailsSurfaceTheError() = runBlocking {
        val releases = mutableListOf<String?>()
        val remote = object : LearningStore by DemoLearningStore() {
            override suspend fun word(id: String, releaseId: String?): Word {
                releases += releaseId
                throw LearningException("WORD_UNAVAILABLE")
            }
        }
        val lookup = lookup(remote) { emptyList() }

        assertEquals(DictionaryLookup.OpenedWord(savedWord, loadConnections = false),
            lookup.detail(savedWord, useLatest = true))
        val failure = runCatching { lookup.detail(savedWord, useLatest = false) }.exceptionOrNull()
        assertEquals("WORD_UNAVAILABLE", (failure as? LearningException)?.code)
        assertEquals(listOf(null, "saved-release"), releases)
    }

    @Test fun completeReleaseOnTheDeviceAnswersWithoutTheServer() = runBlocking {
        val remote = object : LearningStore by DemoLearningStore() {
            override suspend fun quickLookup(query: String): WordPage = error("A device match must not call the server")
            override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage =
                error("A device match must not call the server")
        }
        val lookup = lookup(remote, complete = true) { listOf(savedWord) }

        for (quick in listOf(false, true)) {
            assertEquals(DictionaryLookup.Results.Canonical(WordPage(listOf(savedWord))), lookup.search("cache", quick))
        }
    }

    @Test fun deviceMissAsksTheServerOnceAndDoesNotRepeatTheDeviceSearch() = runBlocking {
        var deviceSearches = 0
        var failure: String? = null
        val page = WordPage(listOf(remoteWord), null, "remote-release")
        val remote = object : LearningStore by DemoLearningStore() {
            override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage =
                failure?.let { throw LearningException(it) } ?: page
        }
        val lookup = lookup(remote, complete = true) { deviceSearches++; emptyList() }

        assertEquals(DictionaryLookup.Results.Canonical(page), lookup.search("sách", quick = false))
        failure = "UNAVAILABLE"
        assertEquals("UNAVAILABLE", searchFailure(lookup))
        assertEquals(2, deviceSearches)
    }

    private suspend fun searchFailure(lookup: DictionaryLookup): String? =
        (runCatching { lookup.search("cache", quick = false) }.exceptionOrNull() as? LearningException)?.code

    private fun lookup(
        remote: LearningStore,
        complete: Boolean = false,
        publishedSearch: suspend () -> List<Word>,
    ): DictionaryLookup {
        val published = object : PublishedDictionary {
            override suspend fun search(query: String) = publishedSearch()
            override suspend fun word(id: String): Word? = null
            override suspend fun resolveLegacy(entry: LocalDictionaryEntry): Word? = null
            override suspend fun hasCompleteRelease() = complete
        }
        return DictionaryLookup(remote, bundled = null, published = published, local = null, history = history, owner = "owner")
    }
}
