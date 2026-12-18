package com.fallen.presentation.features.vocabulary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fallen.domain.model.DuePage
import com.fallen.domain.model.SavedWord
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.domain.port.OfflineSync
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.learning.ConfirmAction
import com.fallen.presentation.features.learning.SavedWords
import com.fallen.presentation.features.learning.isAuthRequired
import com.fallen.presentation.features.learning.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VocabularyUiState(
    val saved: List<SavedWord> = emptyList(),
    val savedCursor: String? = null,
    val savedCount: Int? = null,
    val savedWordIds: Set<String> = emptySet(),
    val savedLoaded: Boolean = false,
    val due: DuePage? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val audioError: String? = null,
    val britishAccent: Boolean = true,
    val authRequired: Boolean = false,
    val confirm: ConfirmAction? = null,
)

/** The learner's saved words and the reviews due today. Owns the [SavedWords] the other screens share. */
class VocabularyViewModel internal constructor(
    store: LearningStore,
    dictionary: DictionaryReader,
    private val speech: SpeechPlayer,
    owner: String,
    initialQuery: String?,
    quick: Boolean,
    local: LocalLearningStore? = null,
    offlineSync: OfflineSync? = null,
) : ViewModel() {
    internal val savedWords = SavedWords(store, local, dictionary, offlineSync, owner, viewModelScope)
    private val mutable = MutableStateFlow(VocabularyUiState())
    val state = mutable.asStateFlow()
    private var savedGeneration = 0
    private var removalTarget: SavedWord? = null

    init {
        viewModelScope.launch {
            savedWords.state.collect { saved -> mutable.update { it.copy(savedWordIds = saved.ids, savedCount = saved.count) } }
        }
        viewModelScope.launch {
            savedWords.state.map { it.revision }.distinctUntilChanged().drop(1).collect {
                if (!state.value.busy) {
                    if (state.value.savedLoaded) refreshSaved(quiet = true)
                    loadDue(quiet = true)
                }
            }
        }
        viewModelScope.launch { savedWords.refreshMembership() }
        if (savedWords.usesSampleVocabulary) syncVocabulary()
        if (initialQuery.isNullOrBlank() && !quick && local == null) refreshSaved()
    }

    fun syncVocabulary() = savedWords.syncSoon()

    fun refreshSaved(quiet: Boolean = false) = viewModelScope.launch {
        val generation = ++savedGeneration
        val selected = savedWords.active
        if (!quiet) mutable.update { it.copy(busy = true, error = null) }
        try {
            val page = selected.saved()
            val count = selected.savedCount()
            if (generation != savedGeneration) return@launch
            if (selected === savedWords.local && page.items.isNotEmpty() && !state.value.savedLoaded) {
                // Device rows show at once; newer dictionary versions replace them below.
                savedWords.addKnown(page.items.map(SavedWord::wordId), count)
                mutable.update { it.copy(saved = page.items, savedLoaded = true, savedCursor = page.cursor) }
            }
            val items = savedWords.latest(page.items)
            if (generation == savedGeneration) {
                savedWords.addKnown(items.map(SavedWord::wordId), count)
                mutable.update { it.copy(saved = items, savedCursor = page.cursor, savedLoaded = true) }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!quiet && generation == savedGeneration) fail(e)
        } finally {
            if (!quiet && generation == savedGeneration) mutable.update { it.copy(busy = false) }
        }
    }

    fun moreSaved() {
        val cursor = state.value.savedCursor ?: return
        if (state.value.busy) return
        val generation = ++savedGeneration
        val selected = savedWords.active
        viewModelScope.launch {
            mutable.update { it.copy(busy = true) }
            try {
                val page = selected.saved(cursor)
                val items = savedWords.latest(page.items)
                if (generation == savedGeneration) {
                    savedWords.addKnown(items.map(SavedWord::wordId))
                    mutable.update { it.copy(saved = (it.saved + items).distinctBy(SavedWord::wordId), savedCursor = page.cursor) }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == savedGeneration) fail(e)
            } finally {
                if (generation == savedGeneration) mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Reloads the due list behind the saved screen without blocking it. */
    fun refreshSavedDue() = viewModelScope.launch {
        mutable.update { it.copy(due = null) }
        try {
            val due = savedWords.active.due()
            mutable.update { it.copy(due = due) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    fun loadDue(quiet: Boolean = false) = viewModelScope.launch {
        val selected = savedWords.active
        if (!quiet) mutable.update { it.copy(due = null, busy = true, error = null) }
        try {
            val due = selected.due()
            mutable.update { it.copy(due = due) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!quiet) fail(e)
        } finally {
            if (!quiet) mutable.update { it.copy(busy = false) }
        }
    }

    fun askRemove(saved: SavedWord) {
        removalTarget = saved
        mutable.update { it.copy(confirm = ConfirmAction.REMOVE_SAVED) }
    }

    fun dismissConfirm() {
        removalTarget = null
        mutable.update { it.copy(confirm = null) }
    }

    fun confirm() {
        val action = state.value.confirm ?: return
        val target = removalTarget
        dismissConfirm()
        if (action == ConfirmAction.REMOVE_SAVED && target != null) remove(target)
    }

    private fun remove(target: SavedWord) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                savedWords.remove(target)
                mutable.update {
                    it.copy(
                        saved = it.saved.filterNot { saved -> saved.wordId == target.wordId },
                        due = it.due?.let { page -> page.copy(items = page.items.filterNot { due -> due.word.id == target.wordId }) },
                    )
                }
            } catch (e: Exception) {
                fail(e)
                savedWords.refreshMembership()
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun setDefaultAccent(british: Boolean) = mutable.update { it.copy(britishAccent = british) }

    fun speak(word: Word, british: Boolean, slow: Boolean = false) {
        mutable.update { it.copy(audioError = null) }
        speech.speak(word, british, slow) { message -> mutable.update { it.copy(audioError = message) } }
    }

    fun clearMessages() = mutable.update { it.copy(error = null, audioError = null) }
    fun dismissAuth() = mutable.update { it.copy(authRequired = false) }

    private fun fail(e: Exception) {
        val message = e.userMessage()
        mutable.update { it.copy(error = message, authRequired = it.authRequired || e.isAuthRequired()) }
    }

    override fun onCleared() {
        speech.stop()
        super.onCleared()
    }
}

internal class VocabularyViewModelFactory(
    private val store: LearningStore,
    private val dictionary: DictionaryReader,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val initialQuery: String?,
    private val quick: Boolean,
    private val local: LocalLearningStore?,
    private val offlineSync: OfflineSync?,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        VocabularyViewModel(store, dictionary, speech, owner, initialQuery, quick, local, offlineSync) as T
}
