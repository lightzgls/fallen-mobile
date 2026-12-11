package com.fallen.presentation.features.games

import com.fallen.core.errors.LearningException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurvivalV4VocabularyTest {
    private fun row(id: String, saved: Boolean) = mapOf<String, Any?>(
        "word" to mapOf("wordId" to id, "version" to 3, "spelling" to id,
            "meanings" to listOf(mapOf("id" to "$id-adj", "partOfSpeech" to "adjective", "text" to "can đảm"))),
        "senseId" to "$id-adj", "primary" to true, "saved" to saved,
    )

    @Test fun synonymWordsKeepTheirOwnIdentityMeaningAndSavedState() {
        val words = decodeV4Vocabulary(mapOf("items" to listOf(row("brave", true), row("bold", false))))
        assertEquals(listOf("brave", "bold"), words.map { it.word.id })
        assertEquals("bold-adj", words[1].senseId)
        assertEquals(3, words[1].word.version)
        assertTrue(words[0].saved)
        assertFalse(words[1].saved)
    }

    @Test(expected = LearningException::class) fun mismatchedSenseCannotBeSavedAsAnotherMeaning() {
        decodeV4Vocabulary(mapOf("items" to listOf(row("brave", false) + ("senseId" to "wrong-sense"))))
    }

    @Test fun noResolvedTurnHasNoWords() {
        assertTrue(decodeV4Vocabulary(mapOf("items" to emptyList<Any>())).isEmpty())
    }
}
