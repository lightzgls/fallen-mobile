package com.fallen.data.content

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.TopicLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** The real KALA content, for builds made after tools/build-offline.ps1. */
class BundledContentTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph = LearningGraph.get(context)
    private val dictionary = graph.dictionary

    @Before fun needsContent() = assumeTrue(AssetContentBundle(context).sha256() != null)

    @Test fun englishAndVietnameseQueriesPutTheCommonWordFirst() = runBlocking {
        for ((query, expected) in listOf("happy" to "happy", "BOOK" to "book", "hạnh phúc" to "happy", "hanh phuc" to "happy")) {
            assertEquals(query, expected, dictionary.search(query).first().spelling)
        }
        assertTrue(dictionary.search("happ").any { it.spelling == "happy" })
        assertTrue(dictionary.search("zzqxv").isEmpty())
        assertTrue(dictionary.search("  ").isEmpty())
    }

    @Test fun commonMisspellingsSuggestTheWord() = runBlocking {
        for ((query, expected) in listOf("recieve" to "receive", "beatiful" to "beautiful", "hapy" to "happy")) {
            assertEquals(query, expected, dictionary.suggest(query).first().spelling)
        }
        assertTrue(dictionary.suggest("zzqxv").isEmpty())
    }

    @Test fun relatedWordsAllOpenTheirOwnEntry() = runBlocking {
        val happy = dictionary.search("happy").first()
        assertEquals(setOf(ConnectionType.SYNONYM, ConnectionType.ANTONYM, ConnectionType.WORD_FAMILY), happy.related.keys)
        val terms = happy.related.mapValues { (_, groups) -> groups.flatMap { it.text.split(", ") } }
        assertTrue("sad" in terms.getValue(ConnectionType.ANTONYM))
        assertTrue("happiness" in terms.getValue(ConnectionType.WORD_FAMILY))
        for (term in terms.values.flatten()) {
            val entry = checkNotNull(dictionary.entry(term)) { "$term has no entry" }
            assertNotEquals(term, happy.id, entry.id)
        }
    }

    @Test fun topicsOfferEveryLevelAndPutLookedUpWordsFirst() = runBlocking {
        val topics = graph.topicContent.topics()
        assertEquals(14, topics.size)
        val pack = checkNotNull(graph.topicContent.pack("travel", listOf("passport"), emptySet()))
        assertEquals("passport", pack.candidates.first().word.spelling)
        assertEquals(TopicLevel.entries.toSet(), pack.candidates.map { it.level }.toSet())
        val first = pack.candidates.first().word.meanings.single().id
        val rest = checkNotNull(graph.topicContent.pack("travel", listOf("passport"), setOf(first)))
        assertFalse(rest.candidates.any { it.word.meanings.single().id == first })
    }
}
