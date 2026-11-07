package com.fallen.presentation.features.learning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.core.errors.LearningException
import java.util.UUID

enum class LearningPage { TODAY, DECKS, DECK, SEARCH, DETAIL, SAVED, DUE, STUDY, RESULT }

data class LearningUiState(
    val page: LearningPage = LearningPage.SEARCH,
    val previousPage: LearningPage = LearningPage.SEARCH,
    val query: String = "",
    val searchItems: List<Word> = emptyList(),
    val localSearchItems: List<LocalDictionaryEntry> = emptyList(),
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
    val decks: List<Deck> = emptyList(),
    val deck: Deck? = null,
    val source: SourceContent? = null,
    val saved: List<SavedWord> = emptyList(),
    val savedCursor: String? = null,
    val savedCount: Int? = null,
    val savedWordIds: Set<String> = emptySet(),
    val savedLoaded: Boolean = false,
    val decksLoaded: Boolean = false,
    val due: DuePage? = null,
    val session: StudySession? = null,
    val studyIndex: Int = 0,
    val flipped: Boolean = false,
    val revealedOnce: Boolean = false,
    val autoRead: Boolean = false,
    val britishAccent: Boolean = true,
    val awaitingResult: Boolean = false,
    val result: StudyResult? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val audioError: String? = null,
    val notice: String? = null,
    val authRequired: Boolean = false,
    val conflict: Boolean = false,
    val pendingRating: RatingRequest? = null,
    val pendingSave: Word? = null,
    val confirm: ConfirmAction? = null,
)

enum class ConfirmAction { CLEAR_HISTORY, REMOVE_SAVED, END_SESSION }

private data class SaveCommand(val word: Word, val origin: String, val studyId: String?, val id: String)

class LearningViewModel(
    private val store: LearningStore,
    private val historyStore: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    initialQuery: String?,
    private val quick: Boolean,
    private val localDictionary: LocalDictionaryReader? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(LearningUiState(query = initialQuery.orEmpty()))
    val state = mutable.asStateFlow()
    private var searchJob: Job? = null
    private var searchGeneration = 0
    private var connectionGeneration = 0
    private var removalTarget: SavedWord? = null
    private var ratingCommand: RatingRequest? = null
    private var endCommandId: String? = null
    private val operationIds = mutableMapOf<String, String>()
    private val saveCommands = mutableMapOf<String, SaveCommand>()
    private var detailGeneration = 0
    private val detailBackStack = mutableListOf<Word>()

    init {
        refreshHistory()
        if (!initialQuery.isNullOrBlank()) setQuery(initialQuery) else if (!quick) refreshSaved()
    }

    fun navigate(page: LearningPage) {
        speech.stop()
        if (page != LearningPage.DETAIL) detailBackStack.clear()
        mutable.update { it.copy(page = page, error = null, notice = null, audioError = null) }
        when (page) {
            LearningPage.DECKS -> loadDecks()
            LearningPage.SAVED -> refreshSaved()
            LearningPage.DUE -> loadDue()
            LearningPage.SEARCH -> refreshHistory()
            else -> Unit
        }
    }

    fun back() {
        speech.stop()
        val uiState = state.value
        when (uiState.page) {
            LearningPage.DETAIL -> {
                val prior = detailBackStack.removeLastOrNull()
                if (prior == null) navigate(uiState.previousPage) else {
                    ++detailGeneration
                    mutable.update { it.copy(word = prior, wordUnavailable = false, relation = ConnectionType.SYNONYM, connections = emptyList(), error = null) }
                    loadConnections(ConnectionType.SYNONYM)
                }
            }
            LearningPage.DECK -> navigate(LearningPage.DECKS)
            LearningPage.DUE -> navigate(LearningPage.SAVED)
            LearningPage.RESULT -> navigate(if (uiState.session?.srs == true) LearningPage.SAVED else if (uiState.session?.source?.deckId != null) LearningPage.DECK else LearningPage.SAVED)
            LearningPage.STUDY -> askEnd()
            else -> navigate(LearningPage.TODAY)
        }
    }

    fun setQuery(query: String) {
        searchJob?.cancel()
        val generation = ++searchGeneration
        mutable.update { it.copy(query = query, searchItems = emptyList(), localSearchItems = emptyList(), searchCursor = null, searchRelease = null, searching = query.isNotBlank(), word = if (quick) null else it.word, localEntry = if (quick) null else it.localEntry, wordUnavailable = false, error = null) }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(300)
            var remoteFailure: Exception? = null
            if (localDictionary != null) {
                launch {
                    try {
                        val local = localDictionary.search(query.trim())
                        if (generation == searchGeneration) {
                            mutable.update { it.copy(localSearchItems = local) }
                            if (DictionaryFallbackPolicy.useLocalResult((remoteFailure as? LearningException)?.code, local.isNotEmpty())) {
                                mutable.update { it.copy(error = null, searching = false) }
                            }
                            if (quick) local.firstOrNull()?.let { summary ->
                                val full = localDictionary.entry(summary.direction, summary.headword) ?: summary
                                if (generation == searchGeneration) mutable.update { DictionaryFallbackPolicy.quickLocal(it, full) }
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        // The bundled dictionary is optional; the canonical lookup can still succeed.
                    }
                }
            }
            launch {
                try {
                    val page = store.search(query.trim())
                    if (generation == searchGeneration) {
                        mutable.update { it.copy(searchItems = page.items, searchCursor = page.cursor, searchRelease = page.releaseId, searching = false) }
                        if (quick) page.items.firstOrNull()?.let { summary ->
                            try {
                                val full = store.word(summary.id, summary.releaseId ?: page.releaseId)
                                if (generation == searchGeneration) {
                                    mutable.update { DictionaryFallbackPolicy.quickCanonical(it, full) }
                                    historyStore.record(owner, full)
                                    refreshHistory()
                                }
                            }
                            catch (e: Exception) { if (e is CancellationException) throw e; if (generation == searchGeneration) fail(e) }
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    remoteFailure = e
                    if (generation == searchGeneration) {
                        if (DictionaryFallbackPolicy.useLocalResult((e as? LearningException)?.code, state.value.localSearchItems.isNotEmpty())) mutable.update { it.copy(searching = false) }
                        else fail(e, searching = true)
                    }
                }
            }
        }
    }

    fun openLocalEntry(entry: LocalDictionaryEntry, from: LearningPage = state.value.page) {
        speech.stop()
        ++detailGeneration
        ++connectionGeneration
        detailBackStack.clear()
        mutable.update { it.copy(page = LearningPage.DETAIL, previousPage = from, word = null, localEntry = entry, connections = emptyList(), connectionsLoading = false, wordUnavailable = false, error = null) }
        val dictionary = localDictionary ?: return
        viewModelScope.launch {
            try {
                val full = dictionary.entry(entry.direction, entry.headword) ?: entry
                if (state.value.localEntry?.key == entry.key) mutable.update { it.copy(localEntry = full) }
            } catch (e: Exception) { if (e is CancellationException) throw e; fail(e) }
        }
    }

    fun moreSearch() {
        val uiState = state.value
        val cursor = uiState.searchCursor ?: return
        if (uiState.searching) return
        val generation = searchGeneration
        mutable.update { it.copy(searching = true) }
        viewModelScope.launch {
            try {
                val page = store.search(uiState.query.trim(), cursor, uiState.searchRelease)
                if (generation == searchGeneration) mutable.update { it.copy(searchItems = it.searchItems + page.items, searchCursor = page.cursor, searchRelease = page.releaseId ?: it.searchRelease, searching = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    fun openWord(word: Word, from: LearningPage = state.value.page) {
        speech.stop()
        val generation = ++detailGeneration
        if (from == LearningPage.DETAIL) state.value.word?.let { detailBackStack.add(it) } else detailBackStack.clear()
        mutable.update { it.copy(page = LearningPage.DETAIL, previousPage = if (from == LearningPage.DETAIL) it.previousPage else from, word = word, localEntry = null, wordUnavailable = false, relation = ConnectionType.SYNONYM, connections = emptyList(), connectionsLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val full = store.word(word.id, word.releaseId)
                if (generation != detailGeneration) return@launch
                mutable.update { if (it.word?.id == word.id) it.copy(word = full) else it }
                historyStore.record(owner, full)
                refreshHistory()
                loadConnections(ConnectionType.SYNONYM)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == detailGeneration) {
                    val unavailable = (e as? LearningException)?.code in setOf("RELEASE_UNAVAILABLE", "WORD_NOT_FOUND", "NOT_FOUND")
                    mutable.update { it.copy(connectionsLoading = false, wordUnavailable = unavailable) }
                    if (unavailable) mutable.update { it.copy(error = "Mục từ không còn khả dụng. Hãy tra cứu lại.") } else fail(e)
                }
            }
        }
    }

    fun openWordId(id: String, from: LearningPage = state.value.page) {
        viewModelScope.launch {
            mutable.update { it.copy(busy = true, error = null) }
            try { openWord(store.word(id), from) } catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun loadConnections(type: ConnectionType) {
        val word = state.value.word ?: return
        val generation = ++connectionGeneration
        mutable.update { it.copy(relation = type, connections = emptyList(), connectionsLoading = true) }
        viewModelScope.launch {
            try {
                val result = store.connections(word, type)
                if (generation == connectionGeneration && state.value.word?.id == word.id) mutable.update { it.copy(connections = result, connectionsLoading = false) }
            } catch (e: Exception) { if (e is CancellationException) throw e; if (generation == connectionGeneration) { mutable.update { it.copy(connectionsLoading = false) }; fail(e) } }
        }
    }

    fun refreshHistory() = viewModelScope.launch {
        try { mutable.update { it.copy(history = historyStore.list(owner), historyLoaded = true) } } catch (e: Exception) { fail(e) }
    }
    fun askClearHistory() { mutable.update { it.copy(confirm = ConfirmAction.CLEAR_HISTORY) } }
    fun askRemove(saved: SavedWord) { removalTarget = saved; mutable.update { it.copy(confirm = ConfirmAction.REMOVE_SAVED) } }
    fun askEnd() { mutable.update { it.copy(confirm = ConfirmAction.END_SESSION) } }
    fun dismissConfirm() { mutable.update { it.copy(confirm = null) } }
    fun confirm() {
        val action = state.value.confirm ?: return
        mutable.update { it.copy(confirm = null) }
        when (action) {
            ConfirmAction.CLEAR_HISTORY -> viewModelScope.launch {
                try { historyStore.clear(owner); refreshHistory() } catch (e: Exception) { fail(e) }
            }
            ConfirmAction.REMOVE_SAVED -> removeSaved()
            ConfirmAction.END_SESSION -> endSession()
        }
    }

    fun loadDecks() = viewModelScope.launch {
        mutable.update { it.copy(busy = true, error = null) }
        try { mutable.update { it.copy(decks = store.decks(), decksLoaded = true) } } catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun openDeck(deck: Deck) {
        speech.stop()
        mutable.update { it.copy(page = LearningPage.DECK, deck = deck, source = null, error = null, busy = true) }
        viewModelScope.launch {
            try { mutable.update { it.copy(source = store.source(StudySource(deck.id, deck.revisionId))) } }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun refreshSaved() = viewModelScope.launch {
        mutable.update { it.copy(busy = true, error = null) }
        try {
            val page = store.saved()
            val count = store.savedCount()
            mutable.update { it.copy(saved = page.items, savedCursor = page.cursor, savedCount = count, savedWordIds = it.savedWordIds + page.items.map { saved -> saved.wordId }, savedLoaded = true) }
        } catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun moreSaved() {
        val cursor = state.value.savedCursor ?: return
        viewModelScope.launch {
            mutable.update { it.copy(busy = true) }
            try { val page = store.saved(cursor); mutable.update { it.copy(saved = it.saved + page.items, savedCursor = page.cursor) } }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun saveWord(word: Word, origin: String = "DICTIONARY") = viewModelScope.launch {
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        val studyId = state.value.session?.id.takeIf { origin == "FLASHCARD" }
        val key = "save:${word.id}:$origin:${studyId.orEmpty()}"
        val command = saveCommands.getOrPut(key) { SaveCommand(word, origin, studyId, UUID.randomUUID().toString()) }
        try {
            store.save(command.word, command.id, command.origin, command.studyId)
            saveCommands.remove(key)
            mutable.update { it.copy(notice = "Đã lưu ${command.word.spelling}", pendingSave = null, authRequired = false, savedWordIds = it.savedWordIds + command.word.id, savedCount = if (command.word.id in it.savedWordIds) it.savedCount else it.savedCount?.plus(1)) }
            refreshSaved()
        } catch (e: Exception) {
            if (isAuth(e)) mutable.update { it.copy(authRequired = true, pendingSave = word, notice = "Đăng nhập để lưu từ") }
            else fail(e)
        } finally { mutable.update { it.copy(busy = false) } }
    }
    fun retryPendingSave() { state.value.pendingSave?.let { saveWord(it) } }
    fun dismissAuth() { mutable.update { it.copy(authRequired = false) } }
    private fun removeSaved() {
        val target = removalTarget ?: return
        if (state.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            val key = "remove:${target.wordId}:${target.membershipVersion}"
            val command = operationIds.getOrPut(key) { UUID.randomUUID().toString() }
            try { store.remove(target, command); operationIds.remove(key); mutable.update { it.copy(savedWordIds = it.savedWordIds - target.wordId, savedCount = it.savedCount?.minus(1)) }; refreshSaved() }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun loadDue() = viewModelScope.launch {
        mutable.update { it.copy(due = null, busy = true, error = null) }
        try { mutable.update { it.copy(due = store.due()) } } catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun startDeck(mode: String, wordId: String? = null) {
        val deck = state.value.deck ?: return
        start(StudySource(deck.id, deck.revisionId), mode, wordId)
    }
    fun startSaved(mode: String = "CONTINUE", wordId: String? = null) = start(StudySource(), mode, wordId)
    private fun start(source: StudySource, mode: String, wordId: String?) = viewModelScope.launch {
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        val key = "start:${source.deckId}:${source.revisionId}:$mode:$wordId"
        val command = operationIds.getOrPut(key) { UUID.randomUUID().toString() }
        try { enterSession(store.start(source, mode, wordId, command)); operationIds.remove(key) }
        catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun startReview() = viewModelScope.launch {
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        val command = operationIds.getOrPut("review") { UUID.randomUUID().toString() }
        try { enterSession(store.startReview(command)); operationIds.remove("review") }
        catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    private fun enterSession(session: StudySession) {
        speech.stop(); ratingCommand = null; endCommandId = null
        mutable.update { it.copy(page = LearningPage.STUDY, session = session, studyIndex = 0, flipped = false, revealedOnce = false, result = null, pendingRating = null, conflict = false, awaitingResult = false, notice = null) }
        autoReadCurrent()
    }
    fun flip() { mutable.update { it.copy(flipped = !it.flipped, revealedOnce = it.revealedOnce || !it.flipped) } }
    fun setAutoRead(enabled: Boolean) { mutable.update { it.copy(autoRead = enabled) } }
    private fun autoReadCurrent() { val uiState = state.value; if (uiState.autoRead && uiState.session?.srs == false) uiState.session?.words?.getOrNull(uiState.studyIndex)?.let { speak(it, uiState.britishAccent) } }
    fun selectAccent(word: Word, british: Boolean) { mutable.update { it.copy(britishAccent = british) }; speak(word, british) }
    fun speak(word: Word, british: Boolean, slow: Boolean = false) {
        mutable.update { it.copy(audioError = null) }
        speech.speak(word, british, slow) { mutable.update { it.copy(audioError = "Chưa phát được âm thanh. Vui lòng thử lại.") } }
    }
    fun stopSpeech() = speech.stop()

    fun rate(choice: RatingChoice) {
        val uiState = state.value
        val session = uiState.session ?: return
        val word = session.words.getOrNull(uiState.studyIndex) ?: return
        if (!uiState.flipped || !uiState.revealedOnce || uiState.busy || uiState.conflict || uiState.awaitingResult || (ratingCommand != null && ratingCommand?.choice != choice)) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            var ratingAccepted = false
            try {
                val request = if (ratingCommand?.wordId != word.id || ratingCommand?.choice != choice) {
                    RatingRequest(session.id, word.id, choice, UUID.randomUUID().toString(), store.ratingContext(session.id, word.id))
                } else ratingCommand!!
                ratingCommand = request
                mutable.update { it.copy(pendingRating = request, conflict = false) }
                val receipt = store.rate(request)
                ratingAccepted = true
                ratingCommand = null
                if (choice == RatingChoice.NOT_REMEMBERED && !session.srs) mutable.update { it.copy(savedWordIds = it.savedWordIds + word.id, savedCount = if (word.id in it.savedWordIds) it.savedCount else it.savedCount?.plus(1)) }
                mutable.update { it.copy(pendingRating = null) }
                if (receipt.completed) {
                    mutable.update { it.copy(awaitingResult = true) }
                    finishSession(session)
                } else {
                    val nextIndex = receipt.nextWordId?.let { id -> session.words.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: (uiState.studyIndex + 1)
                    if (nextIndex >= session.words.size) {
                        mutable.update { it.copy(awaitingResult = true) }
                        finishSession(session)
                    } else {
                        speech.stop()
                        mutable.update { it.copy(studyIndex = nextIndex, flipped = false, revealedOnce = false, pendingRating = null, notice = null) }
                        autoReadCurrent()
                    }
                }
            } catch (e: Exception) {
                if (isConflict(e) && !ratingAccepted) {
                    ratingCommand = null
                    mutable.update { it.copy(conflict = true, pendingRating = null, error = "Dữ liệu học đã thay đổi. Kết thúc buổi này rồi tải lại danh sách.") }
                } else fail(e)
            } finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun retryRating() { state.value.pendingRating?.let { rate(it.choice) } }
    fun resolveConflict() { if (state.value.conflict) endSession() }
    fun endSession() {
        val session = state.value.session ?: return
        if (state.value.busy) return
        speech.stop()
        mutable.update { it.copy(busy = true, awaitingResult = true, error = null) }
        viewModelScope.launch {
            try { finishSession(session) }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    private suspend fun finishSession(session: StudySession) {
        val command = endCommandId ?: UUID.randomUUID().toString().also { endCommandId = it }
        val result = store.end(session.id, command)
        mutable.update { it.copy(page = LearningPage.RESULT, result = result, pendingRating = null, awaitingResult = false) }
    }

    fun clearNotice() { mutable.update { it.copy(notice = null) } }
    fun clearError() { mutable.update { it.copy(error = null, audioError = null) } }
    private fun fail(e: Exception, searching: Boolean = false) {
        if (e is CancellationException) throw e
        if (isAuth(e)) mutable.update { it.copy(authRequired = true) }
        mutable.update { it.copy(error = userMessage(e), searching = if (searching) false else it.searching) }
    }
    private fun isAuth(e: Exception) = (e as? LearningException)?.code in setOf("UNAUTHENTICATED", "AUTH_REQUIRED")
    private fun isConflict(e: Exception) = (e as? LearningException)?.code in setOf("CONFLICT", "STALE", "FAILED_PRECONDITION")
    private fun userMessage(e: Exception): String = when ((e as? LearningException)?.code) {
        "UNAUTHENTICATED", "AUTH_REQUIRED" -> "Đăng nhập để tiếp tục."
        "PERMISSION_DENIED" -> "Bạn không có quyền thực hiện thao tác này."
        "CONFLICT", "STALE", "FAILED_PRECONDITION" -> "Dữ liệu đã thay đổi. Vui lòng tải lại và thử lại."
        "WORD_NOT_FOUND", "NOT_FOUND", "RELEASE_UNAVAILABLE" -> "Không tìm thấy mục từ này. Vui lòng tra cứu lại."
        "DECK_NOT_FOUND", "REVISION_NOT_FOUND" -> "Bộ từ không còn khả dụng. Vui lòng tải lại."
        "WORD_VERSION_INVALID" -> "Mục từ đã có bản mới. Vui lòng tra cứu lại."
        "EMPTY_SOURCE" -> "Chưa có từ để học hoặc ôn."
        "VALIDATION_FAILED", "INVALID_ARGUMENT" -> "Thông tin chưa hợp lệ. Vui lòng kiểm tra và thử lại."
        "COMMAND_PENDING" -> "Thao tác đang được xử lý. Vui lòng thử lại sau."
        "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN" -> "Chưa kết nối được. Vui lòng thử lại."
        "RESOURCE_EXHAUSTED" -> "Máy chủ đang bận. Vui lòng thử lại."
        "INVALID_RESPONSE" -> "Chưa đọc được dữ liệu. Vui lòng thử lại."
        else -> "Đã có lỗi. Vui lòng thử lại."
    }
    override fun onCleared() { searchJob?.cancel(); speech.stop(); super.onCleared() }
}

class LearningViewModelFactory(
    private val store: LearningStore,
    private val history: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val initialQuery: String?,
    private val quick: Boolean,
    private val localDictionary: LocalDictionaryReader? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = LearningViewModel(store, history, speech, owner, initialQuery, quick, localDictionary) as T
}
