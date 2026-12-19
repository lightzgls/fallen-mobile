package com.fallen.presentation.features.practice

import com.fallen.domain.model.GameMode
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPracticeTest {
    private fun word(index: Int, meaning: String = "nghĩa $index") =
        Word("id-$index", 1, "word $index", meanings = listOf(Meaning("meaning-$index", "", meaning)))

    @Test fun bothModesCanBeSelectedWhenBothAreAvailable() {
        val words = (1..6).map { word(it) }
        val modes = (0..30).map { ReviewPractice(words, canListen = true, Random(it)).mode }.toSet()
        assertEquals(GameMode.entries.toSet(), modes)
    }

    @Test fun matchingKeepsAllReviewedWordsAndGradesTheFirstAttempt() {
        val words = (1..7).map { word(it, if (it <= 2) "trùng nghĩa" else "nghĩa $it") }
        val practice = ReviewPractice(words, canListen = false, Random(0))
        val played = mutableListOf<Word>()
        val missed = practice.words.first()
        practice.selectWord(missed.id)
        practice.selectMeaning(practice.words[1].id)

        while (true) {
            assertEquals(practice.words.size, practice.words.map(ReviewPractice::meaning).distinct().size)
            played += practice.words
            practice.words.forEach {
                practice.selectWord(it.id)
                practice.selectMeaning(it.id)
            }
            assertTrue(practice.roundComplete)
            if (practice.lastRound) break
            practice.advance()
        }

        assertEquals(words.map { it.id }.sorted(), played.map { it.id }.sorted())
        assertEquals(6, practice.result().correct)
        assertEquals(listOf(missed.id), practice.result().needsPractice)
    }

    @Test fun oneWordUsesListeningAndNormalizesTheAnswer() {
        val practice = ReviewPractice(listOf(word(1)), canListen = true, Random(0))
        assertEquals(GameMode.LISTEN_AND_TYPE, practice.mode)
        practice.checkListening("  WORD   1  ")
        assertTrue(practice.roundComplete)
        assertEquals(1, practice.result().correct)
    }
}
