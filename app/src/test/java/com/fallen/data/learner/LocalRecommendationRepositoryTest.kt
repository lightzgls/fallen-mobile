package com.fallen.data.learner

import com.fallen.core.errors.LearningException
import com.fallen.data.content.TopicSenses
import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.data.local.learning.OfflineTopicPack
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class LocalRecommendationRepositoryTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val queries = mutableListOf<String>()
    private val learned = mutableSetOf<String>()
    private val encountered = mutableSetOf<String>()
    private val recalls = mutableMapOf<String, List<TopicRecall>>()
    private var topics = listOf("food", "travel", "home", "health")

    private fun ids(topic: String, level: TopicLevel) = (1..15).map { "$topic-$level-" + it.toString().padStart(2, '0') }

    /** Fifteen words per topic and level, named like "food-A2-03". */
    private val content = object : TopicSenses {
        override suspend fun topics() = topics.map { LearningTopic(it, "Chủ đề $it") }
        override suspend fun topicsOf(queries: List<String>) = queries.map { it.substringBefore('-') }.distinct()
        override suspend fun pack(topic: String, queries: List<String>, excluded: Set<String>) = OfflineTopicPack(
            "release",
            TopicLevel.entries.flatMap { level ->
                ids(topic, level).filter { it !in excluded }.map { id ->
                    OfflineTopicCandidate(Word(id, 1, id, meanings = listOf(Meaning(id, "noun", id)), releaseId = "release"), level)
                }
            },
        )
        override suspend fun senses(ids: Collection<String>) = emptyMap<String, Word>()
    }
    private val history = object : HistoryStore {
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun recentQueries(owner: String) = queries
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }
    private val progress = object : LearnerProgress {
        override suspend fun learnedMeanings(owner: String) = learned
        override suspend fun encounteredMeanings(owner: String) = encountered
        override suspend fun recalls(owner: String, topicId: String) = recalls[topicId].orEmpty()
        override suspend fun lastTopic(owner: String): String? = null
    }
    private val repository = LocalRecommendationRepository(content, history, progress, { 1_000L }, { today })

    private fun session(interests: List<String>, feedback: AdaptiveFeedbackSnapshot = AdaptiveFeedbackSnapshot()) =
        runBlocking { repository.fetchSession("learner", LearnerProfile(interests, CefrLevel.A2), feedback) }

    @Test fun fillsTheSessionFromOneInterestAtTheLearnersLevel() {
        val session = session(listOf("food"))
        assertEquals("food", session.topicId)
        assertEquals("Buổi học · Chủ đề food", session.title)
        assertEquals(10, session.items.size)
        assertTrue(session.items.all { it.topicId == "food" && it.level == CefrLevel.A2 && !it.isChallenge })
    }

    @Test fun interestsTakeTurnsAndTheLookedUpTopicComesFirst() {
        queries += listOf("health-A2-01", "health-A1-02")
        val session = session(listOf("food", "travel"))
        assertEquals("health", session.topicId)
        assertEquals(setOf("health", "food", "travel"), session.items.map { it.topicId }.toSet())
        assertTrue(session.items.groupBy { it.topicId }.values.all { it.size in 3..4 })
        assertTrue("A word just looked up is not new", session.items.none { it.spelling in queries })
    }

    @Test fun leavesOutWordsAlreadyMetUntilNothingElseIsLeft() {
        encountered += session(listOf("food")).items.map { it.meaningId }
        assertTrue(session(listOf("food")).items.none { it.meaningId in encountered })

        encountered += TopicLevel.entries.flatMap { ids("food", it) }
        learned += "food-A2-01"
        val last = session(listOf("food"))
        assertEquals(10, last.items.size)
        assertTrue(last.items.none { it.meaningId == "food-A2-01" })
    }

    @Test fun addsHarderWordsOnceTheLevelIsMasteredButNotAfterABadSession() {
        recalls["food"] = listOf(1L, 2L).flatMap { ago ->
            (1..3).map { TopicRecall("food-A2-0$it", TopicLevel.A2, today.minusDays(ago), remembered = true) }
        }
        val session = session(listOf("food"))
        assertEquals(listOf(CefrLevel.B1, CefrLevel.B1), session.items.filter(RecommendedWordItem::isChallenge).map { it.level })
        assertTrue(session.items.takeLast(2).all(RecommendedWordItem::isChallenge))
        assertEquals(2, session.adaptationSummary?.challengeWordIds?.size)

        val tired = session(listOf("food"), AdaptiveFeedbackSnapshot(recentAccuracyPercent = 40))
        assertTrue(tired.items.none(RecommendedWordItem::isChallenge))
    }

    @Test fun unknownInterestsFallBackToTheFirstTopic() {
        assertEquals("food", session(listOf("military")).topicId)
    }

    @Test fun withoutContentItSaysSo() {
        topics = emptyList()
        try {
            session(listOf("food"))
            fail("Expected an error")
        } catch (error: LearningException) {
            assertEquals("RELEASE_UNAVAILABLE", error.code)
        }
    }
}
