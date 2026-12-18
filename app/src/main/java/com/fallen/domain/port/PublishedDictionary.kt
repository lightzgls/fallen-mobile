package com.fallen.domain.port

import com.fallen.domain.model.Word

interface PublishedDictionary {
    suspend fun search(query: String): List<Word>
    suspend fun word(id: String): Word?
    suspend fun resolveLegacy(entry: LocalDictionaryEntry): Word?
    /** True once a real published release is stored on the device, not only the bundled sample words. */
    suspend fun hasCompleteRelease(): Boolean
    /** True when the device is offline and only the bundled sample words can answer. */
    val offline: Boolean get() = false
}

data class DictionaryChange(
    val id: String,
    val word: Word?,
    val aliases: List<String> = emptyList(),
    val sourceKeys: List<String> = emptyList(),
)

data class DictionaryChanges(val releaseId: String, val cursor: String?, val items: List<DictionaryChange>)
