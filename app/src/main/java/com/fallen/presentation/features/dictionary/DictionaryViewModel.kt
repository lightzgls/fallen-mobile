package com.fallen.presentation.features.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fallen.domain.model.Connection
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.OfflineSync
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
    val searchCursor: String? = null,
    val searchRelease: String? = null,
    val searching: Boolean = false,
    val history: List<Word> = emptyList(),
    val historyLoaded: Boolean = false,
    val word: Word? = null,
    val localEntry: LocalDictionaryEntry? = null,
    val wordUnavailable: Boolean = false,
    val connections: List<Connection> = emptyList(),
    val connectionsLoading: Boolean = false,
    val relation: ConnectionType = ConnectionType.SYNONYM,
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
    store: LearningStore,
    private val historyStore: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    initialQuery: String?,
    private val quick: Boolean,
    private val savedWords: SavedWords,
    offlineSync: OfflineSync? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(DictionaryUiState(query = initialQuery.orEmpty()))
    val state = mutable.asStateFlow()
    private val dictionary = DictionaryLookup(store, offlineSync?.published, savedWords.local, historyStore, owner)
    private var searchJob: Job? = null
    private var searchGeneration = 0
    private var detailGeneration = 0
    private var connectionGeneration = 0
    /** Words opened from a detail page, so Back returns to them before leaving the detail screen. */
    private val detailBackStack = mutableListOf<Word>()

    init {
        viewModelScope.launch { savedWords.state.collect { saved -> mutable.update { it.copy(savedWordIds = saved.ids) } } }
        refreshHistory()
        if (!initialQuery.isNullOrBlank()) startSearch(initialQuery, debounce = !quick)
    }

    fun setQuery(query: String) = startSearch(query, debounce = true)

    /** The device dictionary has a new release: repeat the search on screen so results use it. */
    fun dictionaryUpdated(searchShown: Boolean) {
        val query = state.value.query
        if (!quick && searchShown && query.isNotBlank()) setQuery(query)
    }

    private fun startSearch(query: String, debounce: Boolean) {
        searchJob?.cancel()
        if (quick) speech.stop()
        val generation = ++searchGeneration
        mutable.update {
            it.copy(
                query = query, searchItems = emptyList(), searchCursor = null, searchRelease = null,
                searching = query.isNotBlank(), word = if (quick) null else it.word,
                localEntry = if (quick) null else it.localEntry, wordUnavailable = false, error = null, audioError = null,
            )
        }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            if (debounce) delay(300)
            val key = query.trim()
            try {
                val page = dictionary.search(key, quick)
                if (generation != searchGeneration) return@launch
                val word = if (quick) page.items.firstOrNull() else null
                mutable.update {
                    it.copy(
                        searchItems = page.items,
                        searchCursor = page.cursor,
                        searchRelease = page.releaseId,
                        searching = false,
                        word = word ?: it.word,
                        localEntry = if (word == null) it.localEntry else null,
                    )
                }
                dictionary.recordQuery(key)
                if (generation == searchGeneration) recordLookup(word)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    fun moreSearch() {
        val uiState = state.value
        val cursor = uiState.searchCursor ?: return
        if (uiState.searching) return
        val generation = searchGeneration
        mutable.update { it.copy(searching = true, error = null) }
        searchJob = viewModelScope.launch {
            try {
                val page = dictionary.more(uiState.query.trim(), cursor, uiState.searchRelease)
                if (generation == searchGeneration) mutable.update {
                    it.copy(searchItems = it.searchItems + page.items, searchCursor = page.cursor,
                        searchRelease = page.releaseId ?: it.searchRelease, searching = false)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    private suspend fun recordLookup(word: Word?) {
        if (word == null) return
        dictionary.record(word)
        refreshHistory()
    }

    /**
     * Shows [word] on the detail screen. [related] keeps the word on screen now so Back returns to
     * it; [useLatest] asks the device dictionary for a newer version, as saved words may be old.
     */
    fun openWord(word: Word, related: Boolean = false, useLatest: Boolean = false) {
        if (!word.id.startsWith("local:")) {
            openSnapshot(word, related, useLatest)
            return
        }
        speech.stop()
        val generation = ++detailGeneration
        ++connectionGeneration
        mutable.update { it.copy(word = null, localEntry = null, wordUnavailable = false, connections = emptyList(), error = null, audioError = null) }
        viewModelScope.launch {
            try {
                val original = dictionary.originalEntry(word.id)
                if (generation != detailGeneration) return@launch
                if (original != null) openLocalEntry(original) else openSnapshot(word, related, useLatest)
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun openLocalEntry(entry: LocalDictionaryEntry) {
        speech.stop()
        val generation = ++detailGeneration
        ++connectionGeneration
        detailBackStack.clear()
        mutable.update {
            it.copy(word = null, localEntry = entry, connections = emptyList(), connectionsLoading = false,
                wordUnavailable = false, error = null, audioError = null)
        }
        viewModelScope.launch {
            try {
                val opened = dictionary.openEntry(entry)
                if (generation == detailGeneration && state.value.localEntry?.key == entry.key) {
                    mutable.update { it.copy(localEntry = opened.entry, word = opened.snapshot) }
                    recordLookup(opened.snapshot)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fail(e)
            }
        }
    }

    private fun openSnapshot(word: Word, related: Boolean, useLatest: Boolean, resolved: Boolean = false) {
        speech.stop()
        val generation = ++detailGeneration
        if (related) state.value.word?.let { detailBackStack.add(it) } else detailBackStack.clear()
        mutable.update {
            it.copy(word = word, localEntry = null, wordUnavailable = false, relation = ConnectionType.SYNONYM,
                connections = emptyList(), connectionsLoading = true, error = null, audioError = null)
        }
        viewModelScope.launch {
            try {
                val opened = dictionary.detail(word, useLatest = useLatest, resolved = resolved,
                    stillSelected = { generation == detailGeneration }) ?: return@launch
                if (generation != detailGeneration) return@launch
                mutable.update {
                    if (it.word?.id != word.id) it
                    else it.copy(word = opened.word, connectionsLoading = opened.loadConnections)
                }
                recordLookup(opened.word)
                if (opened.loadConnections && generation == detailGeneration) loadConnections(ConnectionType.SYNONYM)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == detailGeneration) {
                    val unavailable = dictionary.isUnavailable(e)
                    mutable.update { it.copy(connectionsLoading = false, wordUnavailable = unavailable) }
                    if (unavailable) mutable.update { it.copy(error = "Mục từ không còn khả dụng. Hãy tra cứu lại.") }
                    else fail(e)
                }
            }
        }
    }

    /** Opens a word known only by id, such as one tapped on the home-screen widget. */
    fun openWordId(id: String) {
        speech.stop()
        val generation = ++detailGeneration
        detailBackStack.clear()
        mutable.update { it.copy(word = null, localEntry = null, wordUnavailable = false, busy = true, error = null) }
        viewModelScope.launch {
            try {
                val word = dictionary.word(id)
                if (generation != detailGeneration) return@launch
                if (id.startsWith("local:")) openWord(word) else openSnapshot(word, related = false, useLatest = false, resolved = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun loadConnections(type: ConnectionType) {
        val word = state.value.word ?: return
        val generation = ++connectionGeneration
        mutable.update { it.copy(relation = type, connections = emptyList(), connectionsLoading = true) }
        viewModelScope.launch {
            try {
                val result = dictionary.connections(word, type)
                if (generation == connectionGeneration && state.value.word?.id == word.id) {
                    mutable.update { it.copy(connections = result, connectionsLoading = false) }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == connectionGeneration) {
                    mutable.update { it.copy(connectionsLoading = false) }
                    fail(e)
                }
            }
        }
    }

    /** Steps back through related words; false when the detail screen itself should close. */
    fun backInDetail(): Boolean {
        val prior = detailBackStack.removeLastOrNull() ?: return false
        speech.stop()
        ++detailGeneration
        mutable.update { it.copy(word = prior, wordUnavailable = false, relation = ConnectionType.SYNONYM, connections = emptyList(), error = null) }
        loadConnections(ConnectionType.SYNONYM)
        return true
    }

    /** The detail screen closed: drop answers still on their way for it. */
    fun leaveDetail() {
        ++detailGeneration
        ++connectionGeneration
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
    private val store: LearningStore,
    private val history: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val initialQuery: String?,
    private val quick: Boolean,
    private val savedWords: SavedWords,
    private val offlineSync: OfflineSync?,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        DictionaryViewModel(store, history, speech, owner, initialQuery, quick, savedWords, offlineSync) as T
}
