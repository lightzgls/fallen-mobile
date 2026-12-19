package com.fallen.data.game

import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchRoundOrderTest {
    private fun word(id: String, meaning: String) = Word(id, 1, id, meanings = listOf(Meaning("m-$id", "noun", meaning)))

    @Test fun wordsSharingPartOfAMeaningGoToDifferentRounds() {
        val words = listOf(
            word("house", "nhà"), word("home", "nhà; mái ấm"), word("ticket", "vé"), word("pass", "thẻ, vé"), word("sea", "biển"), word("road", "đường"),
        )
        val ordered = withDistinctMeanings(words, 2)
        assertEquals(words.toSet(), ordered.toSet())
        ordered.chunked(2).forEach { (first, second) ->
            val shared = first.meaningParts() intersect second.meaningParts()
            assertTrue("${first.id} and ${second.id} share $shared", shared.isEmpty())
        }
    }

    @Test fun tooFewDifferentMeaningsStillKeepEveryWord() {
        val words = listOf(word("house", "nhà"), word("home", "nhà"), word("household", "nhà"))
        assertEquals(words, withDistinctMeanings(words, 3))
    }

    private fun Word.meaningParts() = meanings.first().text.split(',', ';').map { it.trim() }.toSet()
}
