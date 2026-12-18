package com.fallen.presentation.features.learning

import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Connection
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordPage
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalLearningStore
import com.fallen.domain.port.PublishedDictionary
import com.fallen.domain.store.LearningStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

private const val SEARCH_TIMEOUT_MILLIS = 8_000L
private val transientErrors = setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN")
private val retiredErrors = setOf("WORD_NOT_FOUND", "WORD_UNAVAILABLE")
private val unavailableErrors = retiredErrors + setOf("RELEASE_UNAVAILABLE", "NOT_FOUND")

internal class DictionaryLookup(
    private val remote: LearningStore,
    private val published: PublishedDictionary?,
    private val local: LocalLearningStore?,
    private val history: HistoryStore,
    private val owner: String,
) {
    /** A word saved from the old bundled dictionary, with the local copy made when it was saved. */
    data class OpenedEntry(val entry: LocalDictionaryEntry, val snapshot: Word?)

    data class OpenedWord(val word: Word, val loadConnections: Boolean)

    suspend fun search(query: String, quick: Boolean): WordPage {
        // A complete release on the device answers without a network round trip; the server
        // is asked only for queries it cannot match, such as Vietnamese or newer words.
        val searchedOnDevice = readLocal { published?.hasCompleteRelease() } == true
        if (searchedOnDevice) {
            val onDevice = readLocal { published?.search(query) }.orEmpty()
            currentCoroutineContext().ensureActive()
            if (onDevice.isNotEmpty()) return WordPage(onDevice)
        }

        if ((published as? com.fallen.data.local.dictionary.PublishedDictionaryDatabase)?.offline == true) {
            return WordPage(published.search(query))
        }
        return try {
            withSearchTimeout {
                if (quick) remote.quickLookup(query) else remote.search(query)
            }
        } catch (error: LearningException) {
            if (error.code !in transientErrors || searchedOnDevice) throw error
            val cached = readLocal { published?.search(query) }.orEmpty()
            if (cached.isEmpty()) throw error
            WordPage(cached)
        }
    }

    suspend fun more(query: String, cursor: String, release: String?): WordPage =
        withSearchTimeout { remote.search(query, cursor, release) }

    suspend fun openEntry(entry: LocalDictionaryEntry): OpenedEntry = OpenedEntry(entry, local?.importEntry(entry))

    suspend fun originalEntry(id: String): LocalDictionaryEntry? = local?.originalEntry(id)

    suspend fun word(id: String): Word = cachedWord(id) ?: wordStore(id).word(id)

    suspend fun detail(
        word: Word,
        useLatest: Boolean,
        resolved: Boolean = false,
        stillSelected: () -> Boolean = { true },
    ): OpenedWord? {
        val release = if (useLatest) null else word.releaseId
        val cached = if (resolved) word else cachedWord(word.id, release, word.version)
        if (!stillSelected()) return null

        return try {
            OpenedWord(cached ?: wordStore(word.id).word(word.id, release), loadConnections = true)
        } catch (error: LearningException) {
            val canKeepSnapshot = word.meanings.isNotEmpty() &&
                (error.code in transientErrors || (useLatest && error.code in retiredErrors))
            if (!canKeepSnapshot) throw error
            OpenedWord(word, loadConnections = false)
        }
    }

    suspend fun connections(word: Word, type: ConnectionType): List<Connection> = try {
        wordStore(word.id).connections(word, type)
    } catch (error: LearningException) {
        if (word.meanings.isEmpty() || error.code !in transientErrors) throw error
        emptyList()
    }

    suspend fun recordQuery(query: String) {
        readLocal { history.recordQuery(owner, query) }
    }

    suspend fun record(word: Word) = history.record(owner, word)

    fun isUnavailable(error: Exception): Boolean =
        (error as? LearningException)?.code in unavailableErrors

    private suspend fun cachedWord(id: String, release: String? = null, minimumVersion: Int = 0): Word? {
        // Bundled demo content can change after a word was saved.
        if (remote.isDemo && !id.startsWith("local:")) return null
        fun Word.matches() = version >= minimumVersion && (release == null || releaseId == release)
        return readLocal { published?.word(id) }?.takeIf { it.matches() }
            ?: readLocal { local?.word(id) }?.takeIf { it.matches() }
    }

    private fun wordStore(id: String): LearningStore =
        if (id.startsWith("local:")) checkNotNull(local) { "Local learning unavailable" } else remote

    private suspend fun withSearchTimeout(search: suspend () -> WordPage): WordPage =
        withTimeoutOrNull(SEARCH_TIMEOUT_MILLIS) { search() } ?: throw LearningException("DEADLINE_EXCEEDED")

    private suspend fun <T> readLocal(read: suspend () -> T?): T? = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}
