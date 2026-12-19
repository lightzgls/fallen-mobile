package com.fallen.presentation.features.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Deck
import com.fallen.domain.model.DeckProgress
import com.fallen.domain.model.SourceContent
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.learning.isAuthRequired
import com.fallen.presentation.features.learning.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class DecksUiState(
    val decks: List<Deck> = emptyList(),
    val deckProgress: Map<String, DeckProgress> = emptyMap(),
    val deck: Deck? = null,
    val source: SourceContent? = null,
    val decksLoaded: Boolean = false,
    val decksLoading: Boolean = false,
    val decksError: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val audioError: String? = null,
    val britishAccent: Boolean = true,
    val authRequired: Boolean = false,
)

/** The published decks and the one the learner opened. */
class DecksViewModel(private val store: LearningStore, private val speech: SpeechPlayer) : ViewModel() {
    private val mutable = MutableStateFlow(DecksUiState())
    val state = mutable.asStateFlow()
    private var loadJob: Job? = null

    /** Shows the decks on the device at once, then looks for new ones; being offline only matters while there are none. */
    fun loadDecks() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            mutable.update { it.copy(decksLoading = true, decksError = null) }
            try {
                val onDevice = store.decks()
                if (onDevice.isNotEmpty()) show(onDevice)
                val refreshed = withTimeoutOrNull(12_000) { store.refreshDecks() } ?: throw LearningException("DEADLINE_EXCEEDED")
                if (refreshed != onDevice || onDevice.isEmpty()) show(refreshed)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (state.value.decks.isEmpty()) mutable.update { it.copy(decksError = e.userMessage()) }
            } finally {
                mutable.update { it.copy(decksLoading = false) }
            }
        }
    }

    private suspend fun show(decks: List<Deck>) {
        mutable.update { it.copy(decks = decks, decksLoaded = true) }
        val progress = decks.mapNotNull { deck ->
            try {
                deck.id to store.deckProgress(deck)
            } catch (_: LearningException) {
                null // The deck is still listed, without its progress.
            }
        }.toMap()
        mutable.update { it.copy(deckProgress = progress) }
    }

    fun openDeck(deck: Deck) {
        speech.stop()
        mutable.update { it.copy(deck = deck, source = null, error = null, busy = true) }
        viewModelScope.launch {
            try {
                mutable.update { it.copy(source = store.source(StudySource(deck.id, deck.revisionId))) }
            } catch (e: Exception) {
                val message = e.userMessage()
                mutable.update { it.copy(error = message, authRequired = it.authRequired || e.isAuthRequired()) }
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

    fun clearError() = mutable.update { it.copy(error = null, audioError = null) }
    fun clearMessages() = clearError()
    fun dismissAuth() = mutable.update { it.copy(authRequired = false) }

    override fun onCleared() {
        speech.stop()
        super.onCleared()
    }
}

internal class DecksViewModelFactory(private val store: LearningStore, private val speech: SpeechPlayer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = DecksViewModel(store, speech) as T
}
