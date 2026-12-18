package com.fallen.presentation.features.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.learning.ConfirmAction
import com.fallen.presentation.features.learning.SavedWords
import com.fallen.presentation.features.learning.isAuthRequired
import com.fallen.presentation.features.learning.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DictionaryUiState(
    val query: String = "",
    val searchItems: List<Word> = emptyList(),
    /** [searchItems] are close spellings, because nothing matched the query. */
    val suggested: Boolean = false,
    val searching: Boolean = false,
    val history: List<Word> = emptyList(),
    val historyLoaded: Boolean = false,
    val word: Word? = null,
    val localEntry: LocalDictionaryEntry? = null,
    val wordUnavailable: Boolean = false,
    val savedWordIds: Set<String> = emptySet(),
    val busy: Boolean = false,
    val error: String? = null,
    val audioError: String? = null,
    val britishAccent: Boolean = true,
    val notice: String? = null,
    val authRequired: Boolean = false,
    val confirm: ConfirmAction? = null,
)

/** Search, word detail and lookup history. */
class DictionaryViewModel internal constructor(
    dictionary: DictionaryReader,
    private val historyStore: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    initialQuery: String?,
    private val quick: Boolean,
    private val savedWords: SavedWords,
) : ViewModel() {
    private val mutable = MutableStateFlow(DictionaryUiState(query = initialQuery.orEmpty()))
    val state = mutable.asStateFlow()
    private val lookup = DictionaryLookup(dictionary, savedWords.local, historyStore, owner)
    private var searchJob: Job? = null
    private var searchGeneration = 0
    private var detailGeneration = 0
    /** Words opened from a detail page, so Back returns to them before leaving the detail screen. */
    private val detailBackStack = mutableListOf<Page>()

    /** What the detail screen shows; [entry] is set for words kept from the old bundled dictionary. */
    private data class Page(val word: Word?, val entry: LocalDictionaryEntry?)

    init {
        viewModelScope.launch { savedWords.state.collect { saved -> mutable.update { it.copy(savedWordIds = saved.ids) } } }
        refreshHistory()
        if (!initialQuery.isNullOrBlank()) startSearch(initialQuery, debounce = !quick)
    }

    fun setQuery(query: String) = startSearch(query, debounce = true)

    private fun startSearch(query: String, debounce: Boolean) {
        searchJob?.cancel()
        if (quick) speech.stop()
        val generation = ++searchGeneration
        mutable.update {
            it.copy(
                query = query, searchItems = emptyList(), suggested = false,
                searching = query.isNotBlank(), word = if (quick) null else it.word,
                localEntry = if (quick) null else it.localEntry, wordUnavailable = false, error = null, audioError = null,
            )
        }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            if (debounce) delay(300)
            val key = query.trim()
            try {
                val found = lookup.search(key)
                if (generation != searchGeneration) return@launch
                val word = found.words.firstOrNull().takeIf { quick && !found.suggested }
                mutable.update {
                    it.copy(
                        searchItems = found.words,
                        suggested = found.suggested,
                        searching = false,
                        word = word ?: it.word,
                        localEntry = if (word == null) it.localEntry else null,
                    )
                }
                if (!found.suggested) lookup.recordQuery(key)
                if (generation == searchGeneration) recordLookup(word)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    private suspend fun recordLookup(word: Word?) {
        if (word == null) return
        lookup.record(word)
        refreshHistory()
    }

    /** Shows [word] on the detail screen. [related] keeps the page on screen now, so Back returns to it. */
    fun openWord(word: Word, related: Boolean = false) {
        if (word.id.startsWith("local:")) openOwnCopy(word, related) else openSnapshot(word, related)
    }

    /** Opens the entry for a related [term]; [onMissing] runs when the dictionary has none. */
    fun openTerm(term: String, onMissing: () -> Unit) {
        val generation = detailGeneration
        viewModelScope.launch {
            try {
                val word = lookup.entry(term)
                if (generation != detailGeneration) return@launch
                if (word == null) onMissing() else openWord(word, related = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    private fun openOwnCopy(word: Word, related: Boolean) {
        val generation = leavePage(related)
        mutable.update { it.copy(word = null, localEntry = null, wordUnavailable = false, error = null, audioError = null) }
        viewModelScope.launch {
            try {
                val original = lookup.originalEntry(word.id)
                if (generation != detailGeneration) return@launch
                if (original != null) showEntry(original, generation) else showWord(word, generation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == detailGeneration) fail(e)
            }
        }
    }

    private suspend fun showEntry(entry: LocalDictionaryEntry, generation: Int) {
        mutable.update { it.copy(word = null, localEntry = entry) }
        val opened = lookup.openEntry(entry)
        if (generation != detailGeneration) return
        mutable.update { it.copy(localEntry = opened.entry, word = opened.snapshot) }
        recordLookup(opened.snapshot)
    }

    private fun openSnapshot(word: Word, related: Boolean) {
        val generation = leavePage(related)
        viewModelScope.launch { showWord(word, generation) }
    }

    /** Remembers the page on screen when a related word replaces it; returns the new page's generation. */
    private fun leavePage(related: Boolean): Int {
        speech.stop()
        val shown = state.value
        if (!related) detailBackStack.clear()
        else if (shown.word != null || shown.localEntry != null) detailBackStack.add(Page(shown.word, shown.localEntry))
        return ++detailGeneration
    }

    private suspend fun showWord(word: Word, generation: Int) {
        mutable.update { it.copy(word = word, localEntry = null, wordUnavailable = false, error = null, audioError = null) }
        try {
            val full = lookup.detail(word)
            if (generation != detailGeneration) return
            mutable.update { it.copy(word = full) }
            recordLookup(full)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation != detailGeneration) return
            if ((e as? LearningException)?.code == "WORD_UNAVAILABLE") {
                mutable.update { it.copy(wordUnavailable = true, error = "Mục từ không còn khả dụng. Hãy tra cứu lại.") }
            } else {
                fail(e)
            }
        }
    }

    /** Opens a word known only by id, such as one tapped on the home-screen widget. */
    fun openWordId(id: String) {
        val generation = leavePage(related = false)
        mutable.update { it.copy(word = null, localEntry = null, wordUnavailable = false, busy = true, error = null) }
        viewModelScope.launch {
            try {
                val word = lookup.word(id)
                if (generation == detailGeneration) openWord(word)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Steps back through related words; false when the detail screen itself should close. */
    fun backInDetail(): Boolean {
        val prior = detailBackStack.removeLastOrNull() ?: return false
        speech.stop()
        ++detailGeneration
        mutable.update { it.copy(word = prior.word, localEntry = prior.entry, wordUnavailable = false, error = null) }
        return true
    }

    /** The detail screen closed: drop answers still on their way for it. */
    fun leaveDetail() {
        ++detailGeneration
        detailBackStack.clear()
    }

    fun refreshHistory() = viewModelScope.launch {
        try {
            mutable.update { it.copy(history = historyStore.list(owner), historyLoaded = true) }
        } catch (e: Exception) {
            fail(e)
        }
    }

    fun askClearHistory() = mutable.update { it.copy(confirm = ConfirmAction.CLEAR_HISTORY) }
    fun dismissConfirm() = mutable.update { it.copy(confirm = null) }
    fun confirm() {
        val action = state.value.confirm ?: return
        dismissConfirm()
        if (action == ConfirmAction.CLEAR_HISTORY) viewModelScope.launch {
            try {
                historyStore.clear(owner)
                refreshHistory()
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun saveWord(word: Word) = viewModelScope.launch {
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        try {
            savedWords.save(word)
            mutable.update { it.copy(notice = "Đã lưu ${word.spelling}", authRequired = false) }
        } catch (e: Exception) {
            if (e.isAuthRequired()) mutable.update { it.copy(authRequired = true, notice = "Đăng nhập để lưu từ") }
            else fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }

    fun saveLocalEntry(entry: LocalDictionaryEntry) = viewModelScope.launch {
        if (savedWords.local == null || state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        try {
            val word = savedWords.saveLocalEntry(entry)
            mutable.update { it.copy(word = word, localEntry = entry, notice = "Đã lưu ${word.spelling}") }
        } catch (e: Exception) {
            fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }

    fun setDefaultAccent(british: Boolean) = mutable.update { it.copy(britishAccent = british) }

    fun speak(word: Word, british: Boolean, slow: Boolean = false) {
        mutable.update { it.copy(audioError = null) }
        speech.speak(word, british, slow) { message -> mutable.update { it.copy(audioError = message) } }
    }

    fun clearMessages() = mutable.update { it.copy(error = null, notice = null, audioError = null) }
    fun dismissAuth() = mutable.update { it.copy(authRequired = false) }

    private fun fail(e: Exception, searching: Boolean = false) {
        val message = e.userMessage()
        mutable.update {
            it.copy(error = message, authRequired = it.authRequired || e.isAuthRequired(), searching = if (searching) false else it.searching)
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        speech.stop()
        super.onCleared()
    }
}

internal class DictionaryViewModelFactory(
    private val dictionary: DictionaryReader,
    private val history: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val initialQuery: String?,
    private val quick: Boolean,
    private val savedWords: SavedWords,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        DictionaryViewModel(dictionary, history, speech, owner, initialQuery, quick, savedWords) as T
}
