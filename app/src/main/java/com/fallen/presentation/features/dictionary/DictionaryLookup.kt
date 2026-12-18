package com.fallen.presentation.features.dictionary

import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalLearningStore
import kotlinx.coroutines.CancellationException

/** Finds words for the dictionary screens: in the device dictionary first, then among the learner's own copies. */
internal class DictionaryLookup(
    private val dictionary: DictionaryReader,
    private val local: LocalLearningStore?,
    private val history: HistoryStore,
    private val owner: String,
) {
    /** A word saved from the old bundled dictionary, with the local copy made when it was saved. */
    data class OpenedEntry(val entry: LocalDictionaryEntry, val snapshot: Word?)

    /** [suggested] words do not match the query; they are the closest spellings to it. */
    data class Found(val words: List<Word>, val suggested: Boolean = false)

    suspend fun search(query: String): Found {
        val words = dictionary.search(query)
        return if (words.isNotEmpty()) Found(words) else Found(dictionary.suggest(query), suggested = true)
    }

    /** The entry for [term], such as a related word the learner tapped. */
    suspend fun entry(term: String): Word? = dictionary.entry(term)

    suspend fun openEntry(entry: LocalDictionaryEntry): OpenedEntry = OpenedEntry(entry, local?.importEntry(entry))

    suspend fun originalEntry(id: String): LocalDictionaryEntry? = local?.originalEntry(id)

    suspend fun word(id: String): Word = find(id) ?: throw LearningException("WORD_UNAVAILABLE")

    /** The full entry for [word], which may be a copy with one meaning or from an older dictionary. */
    suspend fun detail(word: Word): Word =
        find(word.id) ?: word.takeIf { it.meanings.isNotEmpty() } ?: throw LearningException("WORD_UNAVAILABLE")

    suspend fun recordQuery(query: String) {
        try {
            history.recordQuery(owner, query)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Recent queries only improve recommendations.
        }
    }

    suspend fun record(word: Word) = history.record(owner, word)

    private suspend fun find(id: String): Word? = dictionary.word(id) ?: local?.word(id)
}
