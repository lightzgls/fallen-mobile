package com.fallen.domain.port

import com.fallen.domain.model.Word
import com.fallen.domain.store.LearningStore

/** Offline learning accepts bundled entries without assigning them a remote identity. */
interface LocalLearningStore : LearningStore {
    suspend fun importEntry(entry: LocalDictionaryEntry): Word
    suspend fun originalEntry(wordId: String): LocalDictionaryEntry?
}
