package com.fallen.presentation.features.dictionary

import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.HistoryStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictionaryLookupTest {
    private val receive = Word("receive", 2, "receive", meanings = listOf(Meaning("m", "verb", "nhận")))
    private val lookup = DictionaryLookup(
        dictionary = object : DictionaryReader {
            override suspend fun search(query: String) = listOf(receive).filter { it.spelling.startsWith(query.lowercase()) }
            override suspend fun suggest(query: String) = if (query == "recieve") listOf(receive) else emptyList()
            override suspend fun word(id: String) = receive.takeIf { it.id == id }
        },
        local = null,
        history = object : HistoryStore {
            override suspend fun record(owner: String, word: Word) = Unit
            override suspend fun list(owner: String) = emptyList<Word>()
            override suspend fun clear(owner: String) = Unit
        },
        owner = "owner",
    )

    @Test fun aMisspeltQueryGetsSuggestionsAndAnUnknownOneGetsNothing() = runBlocking {
        assertEquals(DictionaryLookup.Found(listOf(receive)), lookup.search("rece"))
        assertEquals(DictionaryLookup.Found(listOf(receive), suggested = true), lookup.search("recieve"))
        assertEquals(emptyList<Word>(), lookup.search("zzqxv").words)
    }

    @Test fun aRelatedTermOpensOnlyItsOwnEntry() = runBlocking {
        assertEquals(receive, lookup.entry("Receive"))
        assertNull(lookup.entry("rece"))
    }

    @Test fun detailsFallBackToTheCopyOnScreenUntilItHasNoMeanings() = runBlocking {
        assertEquals(receive, lookup.detail(Word("receive", 1, "receive")))
        val retired = receive.copy(id = "retired")
        assertEquals(retired, lookup.detail(retired))
        val failure = runCatching { lookup.detail(Word("gone", 1, "gone")) }.exceptionOrNull()
        assertEquals("WORD_UNAVAILABLE", (failure as? LearningException)?.code)
    }
}
