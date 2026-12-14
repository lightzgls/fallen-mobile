package com.fallen.domain.port

import com.fallen.domain.model.Word
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface HistoryStore {
    suspend fun list(owner: String): List<Word>
    suspend fun vocabularyLookupIds(owner: String): List<String> =
        list(owner).filter { it.version > 0 && !it.releaseId.isNullOrBlank() }.map { it.id }
    suspend fun recentQueries(owner: String): List<String> = emptyList()
    suspend fun recordQuery(owner: String, query: String) {}
    suspend fun record(owner: String, word: Word)
    suspend fun clear(owner: String)
}

data class SpeechConfiguration(val locale: String, val engineId: String, val voiceName: String, val rate: Float)

private val speechNotInitializing: StateFlow<Boolean> = MutableStateFlow(false)

interface SpeechPlayer {
    val speaking: StateFlow<Boolean> get() = speechNotInitializing
    val initializing: StateFlow<Boolean> get() = speechNotInitializing
    fun configuration(british: Boolean, slow: Boolean): SpeechConfiguration? = null
    fun speak(word: Word, british: Boolean, slow: Boolean = false, onError: (String) -> Unit = {})
    fun stop()
    fun close()
}
