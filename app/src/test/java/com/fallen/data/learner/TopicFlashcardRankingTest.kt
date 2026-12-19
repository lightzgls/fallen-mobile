package com.fallen.data.learner

import com.fallen.data.database.OfflineTopicCandidate
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.TopicDifficulty
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import com.fallen.domain.model.topicMeaningId
import com.fallen.data.learner.selectTopicFlashcards

class TopicFlashcardRankingTest {
    private val today = LocalDate.of(2026, 12, 17)

    @Test
    fun favorsARecentlyLookedUpMeaningWithinTheAllowedLevel() {
        val cards = listOf(card("ticket"), card("train"), card("passport", TopicLevel.B1))
        assertEquals(
            listOf("train", "ticket"),
            select(cards, queries = listOf("passport", " TRAIN ")),
        )
    }

    @Test
    fun aHeadwordLookupAloneDoesNotPromoteAnAmbiguousSense() {
        val cards = listOf(card("ticket"), card("train", sense = "train-noun"), card("train", sense = "train-verb"))
        assertEquals(listOf("ticket", "train-noun"), select(cards, queries = listOf("train")))
    }

    @Test
    fun fillsRemainingSlotsFromEligibleCollectedMeanings() {
        val cards = listOf(card("ticket"), card("train"), card("suitcase"))
        assertEquals(listOf("suitcase", "ticket", "train"), select(cards, collected = setOf("ticket", "train")))
    }

    @Test
    fun onlyRepeatedRecentDifficultyAcrossDaysFavorsEasierCardsAndPausesChallenges() {
        val cards = listOf(card("ticket"), card("train", TopicLevel.A1), card("passport", TopicLevel.B1))
        val misses = listOf(
            TopicRecall("fare", TopicLevel.A2, today, false),
            TopicRecall("journey", TopicLevel.A2, today.minusDays(1), false),
            TopicRecall("luggage", TopicLevel.A2, today.minusDays(2), false),
        )
        val difficulty = TopicDifficulty(TopicLevel.A2, TopicLevel.B1, challengeCount = 1)
        assertEquals(listOf("ticket", "train", "passport"), select(cards, recalls = misses.take(1), difficulty = difficulty))
        assertEquals(listOf("train", "ticket"), select(cards, recalls = misses, difficulty = difficulty))
    }

    private fun select(
        cards: List<OfflineTopicCandidate>,
        queries: List<String> = emptyList(),
        collected: Set<String> = emptySet(),
        recalls: List<TopicRecall> = emptyList(),
        difficulty: TopicDifficulty = TopicDifficulty(TopicLevel.A2),
    ): List<String> = selectTopicFlashcards(cards, collected, queries, difficulty, recalls, today, limit = 10)
        .map(Word::topicMeaningId)

    private fun card(word: String, level: TopicLevel = TopicLevel.A2, sense: String = word) =
        OfflineTopicCandidate(Word(word, 1, word, meanings = listOf(Meaning(sense, "noun", sense))), level)
}
