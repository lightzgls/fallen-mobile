package com.fallen.domain.port

import com.fallen.domain.model.Word

interface HistoryStore {
    suspend fun list(owner: String): List<Word>
    suspend fun record(owner: String, word: Word)
    suspend fun clear(owner: String)
}

interface SpeechPlayer {
    fun speak(word: Word, british: Boolean, slow: Boolean = false, onError: (String) -> Unit = {})
    fun stop()
    fun close()
}
