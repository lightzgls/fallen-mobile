package com.fallen.domain.port

import com.fallen.domain.model.Word

/** The dictionary on this device. It answers without a network. */
interface DictionaryReader {
    /** Words matching an English or Vietnamese [query], best first; empty when there is none. */
    suspend fun search(query: String): List<Word>
    /** Words one typing slip away from [query], most common first. */
    suspend fun suggest(query: String): List<Word> = emptyList()
    suspend fun word(id: String): Word?
    /** The entry written exactly as [term], including another spelling of it ("favorable"). */
    suspend fun entry(term: String): Word? = search(term).firstOrNull { it.spelling.equals(term, ignoreCase = true) }
    /** The dictionary's own entry for a word saved from the old bundled dictionary. */
    suspend fun resolveLegacy(entry: LocalDictionaryEntry): Word? = null
}
