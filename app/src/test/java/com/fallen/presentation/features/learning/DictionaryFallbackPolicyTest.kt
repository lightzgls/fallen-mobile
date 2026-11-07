package com.fallen.presentation.features.learning

import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryFallbackPolicyTest {
    @Test fun transientFailureUsesExistingLocalResult() {
        assertTrue(DictionaryFallbackPolicy.useLocalResult("UNAVAILABLE", true))
        assertTrue(DictionaryFallbackPolicy.useLocalResult("DEADLINE_EXCEEDED", true))
        assertFalse(DictionaryFallbackPolicy.useLocalResult("UNAVAILABLE", false))
    }

    @Test fun businessAndResponseFailuresRemainVisible() {
        assertFalse(DictionaryFallbackPolicy.useLocalResult("RELEASE_UNAVAILABLE", true))
        assertFalse(DictionaryFallbackPolicy.useLocalResult("INVALID_RESPONSE", true))
        assertFalse(DictionaryFallbackPolicy.useLocalResult("PERMISSION_DENIED", true))
    }

    @Test fun canonicalQuickResultWinsInEitherCompletionOrder() {
        val local = LocalDictionaryEntry(DictionaryDirection.ENGLISH_VIETNAMESE, "run", shortMeaning = "chạy")
        val canonical = Word("word-123", 2, "run")

        val localFirst = DictionaryFallbackPolicy.quickCanonical(
            DictionaryFallbackPolicy.quickLocal(LearningUiState(), local), canonical,
        )
        assertEquals(canonical, localFirst.word)
        assertNull(localFirst.localEntry)

        val canonicalFirst = DictionaryFallbackPolicy.quickLocal(
            DictionaryFallbackPolicy.quickCanonical(LearningUiState(), canonical), local,
        )
        assertEquals(canonical, canonicalFirst.word)
        assertNull(canonicalFirst.localEntry)
    }
}
