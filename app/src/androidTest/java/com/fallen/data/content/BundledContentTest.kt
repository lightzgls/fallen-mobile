package com.fallen.data.content

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.TopicLevel
import java.util.UUID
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

    @Test fun everyTopicOpensWithItsOwnBasicWords() = runBlocking {
        val expected = mapOf(
            "food" to "bread", "home" to "house", "people" to "mother", "money" to "price", "travel" to "bus",
            "health" to "hand", "nature" to "tree", "leisure" to "music", "numbers" to "seven", "colors" to "red",
            "technology" to "computer", "science" to "metal", "culture" to "church", "military" to "soldier",
        )
        for (topic in graph.topicContent.topics()) {
            val words = checkNotNull(graph.topicContent.pack(topic.id, emptyList(), emptySet())).candidates
            val first = words.filter { it.level == TopicLevel.A1 }.take(14).map { it.word.spelling }
            assertTrue("${topic.id}: $first", expected.getValue(topic.id) in first)
            assertFalse("${topic.id}: $first", first.any { it in setOf("able", "act", "about", "after", "all") })
            assertTrue(graph.topicContent.offTopic(topic.id, words.map { it.word.meanings.single().id }).isEmpty())
        }
    }

    @Test fun lookedUpWordsLeadToWordsCloseInMeaning() = runBlocking {
        val close = graph.topicContent.similar(listOf("football", "guitar"), 10) { it.spelling != "soccer" }.map { it.spelling }
        assertTrue(close.toString(), "basketball" in close && "violin" in close)
        assertFalse(close.toString(), close.any { it in setOf("football", "guitar", "soccer") })
        assertTrue(graph.topicContent.similar(listOf("zzqxv"), 10) { true }.isEmpty())
    }

    @Test fun theWidgetSuggestsFromLookupsAndTopicsWithoutRepeatingThem() = runBlocking {
        val owner = "widget-" + UUID.randomUUID()
        try {
            assertTrue("a new learner gets topic words", graph.interestWords.words(owner).isNotEmpty())
            graph.learnerProfiles.save(owner, LearnerProfile(listOf("travel"), CefrLevel.A1))
            graph.history.recordQuery(owner, "football")
            val words = graph.interestWords.words(owner)
            Log.i("fallEN-widget", words.joinToString { "${it.spelling}=${it.meanings.first().text}" })
            assertTrue(words.toString(), words.any { it.spelling == "stadium" } && words.any { it.spelling == "bus" })
            assertFalse(words.any { it.spelling == "football" })
            assertEquals(words.map { it.id }, graph.interestWords.words(owner).map { it.id })
            for (word in words) assertEquals(word.spelling, dictionary.word(word.id)?.spelling)
        } finally {
            graph.clearDeletedAccount(owner)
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
