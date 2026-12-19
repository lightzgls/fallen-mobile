package com.fallen.data.learner

import com.fallen.data.content.blendNeighbours
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestWordsTest {
    private fun word(id: String) = Word(id, 1, id, meanings = listOf(Meaning("$id-1", "noun", id), Meaning("$id-2", "noun", id)))
    private val seeds = mutableListOf<String>()

    private fun interests(
        queries: List<String> = emptyList(),
        saved: List<String> = emptyList(),
        learned: Set<String> = emptySet(),
        close: List<String> = emptyList(),
        topics: List<String> = emptyList(),
    ) = InterestWords(
        recentQueries = { queries },
        savedWords = { saved.map(::word) },
        learnedMeanings = { learned },
        similar = { spellings, count, accept -> seeds += spellings; close.map(::word).filter(accept).take(count) },
        topicWords = { topics.map { it to "$it-2" } },
        word = { word(it) },
    )

    private fun words(interests: InterestWords) = runBlocking { interests.words("owner") }

    @Test fun closeWordsAndTopicWordsTakeTurns() {
        val found = words(interests(queries = listOf("bread"), close = listOf("cake", "pie"), topics = listOf("bus", "cake", "car")))
        assertEquals(listOf("cake", "bus", "pie", "car"), found.map { it.spelling })
        assertEquals("bus-2", found[1].meanings.first().id)
    }

    @Test fun savedLookedUpAndLearnedWordsAreLeftOut() {
        val found = words(interests(
            queries = listOf("Bread"), saved = listOf("milk"), learned = setOf("tea-1"),
            close = listOf("bread", "milk", "tea", "rice"), topics = listOf("milk", "egg"),
        ))
        assertEquals(listOf("rice", "egg"), found.map { it.spelling })
        assertEquals(listOf("Bread", "milk"), seeds)
    }

    @Test fun aNewLearnerGetsTopicWordsOnly() {
        assertEquals(listOf("bus"), words(interests(close = listOf("cake"), topics = listOf("bus"))).map { it.spelling })
        assertTrue(seeds.isEmpty())
    }

    @Test fun aWordCloseToTwoLookupsComesFirstAndNewerLookupsCountMore() {
        assertEquals(listOf(3L, 1L, 2L, 4L), blendNeighbours(listOf(listOf(1, 3), listOf(2, 3, 4))))
        assertEquals(emptyList<Long>(), blendNeighbours(listOf(emptyList())))
    }
}
