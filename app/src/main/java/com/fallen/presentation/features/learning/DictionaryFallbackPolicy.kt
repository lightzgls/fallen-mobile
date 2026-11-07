package com.fallen.presentation.features.learning

import com.fallen.domain.model.Word
import com.fallen.domain.port.LocalDictionaryEntry

/** A local result can cover a temporary network failure, not a server contract error. */
internal object DictionaryFallbackPolicy {
    private val transientErrors = setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN")

    fun useLocalResult(errorCode: String?, hasLocalResult: Boolean): Boolean =
        hasLocalResult && errorCode in transientErrors

    fun quickLocal(state: LearningUiState, entry: LocalDictionaryEntry): LearningUiState =
        if (state.word == null) state.copy(localEntry = entry) else state

    fun quickCanonical(state: LearningUiState, word: Word): LearningUiState =
        state.copy(word = word, localEntry = null)
}
