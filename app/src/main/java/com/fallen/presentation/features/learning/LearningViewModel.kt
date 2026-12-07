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
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.core.errors.LearningException
import com.fallen.data.local.dictionary.SampleDictionary
import com.fallen.data.store.OfflineLearningSync
import com.fallen.data.store.TopicStudySync
import com.fallen.presentation.features.games.ReviewPractice
import java.time.Instant
import java.util.UUID

private const val TOPIC_REFILL_REMAINING = 3
private const val DICTIONARY_SEARCH_TIMEOUT_MS = 8_000L

enum class LearningPage { TODAY, DECKS, DECK, TOPICS, TOPIC, SEARCH, DETAIL, SAVED, DUE, STUDY, REVIEW_PRACTICE, RESULT }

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
    val quickMatchedForm: Boolean = false,
    val wordUnavailable: Boolean = false,
    val connections: List<Connection> = emptyList(),
    val connectionsLoading: Boolean = false,
    val relation: ConnectionType = ConnectionType.SYNONYM,
    val decks: List<Deck> = emptyList(),
    val deckProgress: Map<String, DeckProgress> = emptyMap(),
    val deck: Deck? = null,
    val source: SourceContent? = null,
    val saved: List<SavedWord> = emptyList(),
    val savedCursor: String? = null,
    val savedCount: Int? = null,
    val savedWordIds: Set<String> = emptySet(),
    val savedLoaded: Boolean = false,
    val decksLoaded: Boolean = false,
    val decksLoading: Boolean = false,
    val decksError: String? = null,
    val due: DuePage? = null,
    val session: StudySession? = null,
    val studyIndex: Int = 0,
    val flipped: Boolean = false,
    val revealedOnce: Boolean = false,
    val autoRead: Boolean = false,
    val ratingFeedbackVersion: Int = 0,
    val britishAccent: Boolean = true,
    val awaitingResult: Boolean = false,
    val loadingTopicWords: Boolean = false,
    val topicWordsError: String? = null,
    val result: StudyResult? = null,
    val adaptiveFeedbackVersion: Int = 0,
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

enum class ConfirmAction { CLEAR_HISTORY, REMOVE_SAVED, END_SESSION, END_REVIEW_PRACTICE }

private data class SaveCommand(val word: Word, val origin: String, val studyId: String?, val id: String)

class LearningViewModel(
    private val store: LearningStore,
    private val historyStore: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    initialQuery: String?,
    private val quick: Boolean,
    private val localDictionary: LocalDictionaryReader? = null,
    private val localLearningStore: LocalLearningStore? = null,
    private val offlineSync: OfflineLearningSync? = null,
    private val adaptiveFeedback: AdaptiveFeedbackStore? = null,
    private val topicStudyOutbox: TopicStudyOutbox? = null,
    private val topicStudySync: TopicStudySync? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(LearningUiState(query = initialQuery.orEmpty(), page = if (owner == "guest" && initialQuery.isNullOrBlank() && !quick) LearningPage.TODAY else LearningPage.SEARCH))
    val state = mutable.asStateFlow()
    private var searchJob: Job? = null
    private var searchGeneration = 0
    private var connectionGeneration = 0
    private var removalTarget: SavedWord? = null
    private var ratingCommand: RatingRequest? = null
    private var endCommandId: String? = null
    private var completedReviewFlashcards = false
    private var reviewTopicOnly = false
    private var loadTopicWords: (suspend (Set<String>, Int) -> List<Word>)? = null
    private var lastTopicRefillSize: Int? = null
    private var topicRefillTriedAtEnd = false
    private var topicExtensionJob: Job? = null
    private var topicRememberedStreak = 0
    private val topicRatedMeanings = mutableSetOf<String>()
    private val recommendedRatings = linkedMapOf<String, RatingChoice>()
    private var activeRecommendedSession: RecommendedSession? = null
    internal var reviewPractice: ReviewPractice? = null
        private set
    private val operationIds = mutableMapOf<String, String>()
    private val saveCommands = mutableMapOf<String, SaveCommand>()
    private var detailGeneration = 0
    private var savedGeneration = 0
    private var deckLoadJob: Job? = null
    private var localMembershipGeneration = 0
    private var vocabularyJob: Job? = null
    private val detailBackStack = mutableListOf<Word>()
    private fun activeStore(): LearningStore = localLearningStore ?: store
    private fun wordStore(id: String): LearningStore = if (id.startsWith("local:")) localLearningStore ?: error("Local learning unavailable") else store
    private fun sessionStore(id: String): LearningStore = if (id.startsWith("local-session:")) localLearningStore ?: error("Local learning unavailable") else store
    internal fun isRecommendedSession(id: String) = id.startsWith(RECOMMENDED_SESSION_PREFIX)
    private val usesSampleVocabulary get() = owner == "demo" && store.isDemo && localLearningStore != null

    fun syncVocabulary() {
        if ((offlineSync == null && !usesSampleVocabulary) || vocabularyJob?.isActive == true) return
        vocabularyJob = viewModelScope.launch {
            try {
                val changed = offlineSync?.updateVocabulary() ?: mergeSampleVocabulary()
                if (changed) {
                    refreshLocalMembership()
                    if (state.value.page == LearningPage.SAVED && !state.value.busy && state.value.savedLoaded) refreshSaved(quiet = true)
                    if (state.value.page in setOf(LearningPage.TODAY, LearningPage.DUE) && !state.value.busy) loadDue(quiet = true)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Pending writes stay on disk for the next attempt. */ }
        }
    }

    private suspend fun mergeSampleVocabulary(): Boolean {
        val local = localLearningStore ?: return false
        val plans = store.due().items.associateBy { it.word.id }
        return local.mergeVocabulary(store.saved().items.map { saved ->
            val plan = plans[saved.wordId]?.let { RemoteReviewPlan(it.level, it.dueDate, it.planVersion, it.cycleId) }
            RemoteMembership(saved.wordId, saved.membershipVersion, true, saved.word, plan)
        })
    }

    fun dictionaryUpdated() {
        val current = state.value
        if (!quick && current.page == LearningPage.SEARCH && current.query.isNotBlank()) setQuery(current.query)
        if (current.page == LearningPage.SAVED && !current.busy) refreshSaved(quiet = true)
        syncVocabulary()
    }

    init {
        refreshHistory()
        refreshLocalMembership()
        if (usesSampleVocabulary) syncVocabulary()
        if (!initialQuery.isNullOrBlank()) setQuery(initialQuery)
        else if (!quick && localLearningStore == null) refreshSaved()
    }

    private fun refreshLocalMembership() = viewModelScope.launch {
        val local = localLearningStore ?: return@launch
        val generation = ++localMembershipGeneration
        try {
            val ids = local.savedWordIds()
            if (generation == localMembershipGeneration) mutable.update {
                it.copy(savedWordIds = ids, savedCount = ids.size)
            }
        } catch (e: Exception) { if (e is CancellationException) throw e }
    }

    fun navigate(page: LearningPage) {
        speech.stop()
        ++detailGeneration
        ++connectionGeneration
        if (page != LearningPage.DETAIL) detailBackStack.clear()
        mutable.update { it.copy(page = page, error = null, notice = null, audioError = null) }
        when (page) {
            LearningPage.DECKS -> loadDecks()
            LearningPage.SAVED -> { refreshSaved(); refreshSavedDue() }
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
            LearningPage.TOPIC -> navigate(LearningPage.TOPICS)
            LearningPage.DUE -> navigate(LearningPage.SAVED)
            LearningPage.RESULT -> navigate(when {
                uiState.session?.id?.let(::isRecommendedSession) == true -> LearningPage.TODAY
                uiState.session?.source?.isTopic == true -> LearningPage.TOPIC
                uiState.session?.source?.deckId != null -> LearningPage.DECK
                else -> LearningPage.SAVED
            })
            LearningPage.STUDY -> askEnd()
            LearningPage.REVIEW_PRACTICE -> mutable.update { it.copy(confirm = ConfirmAction.END_REVIEW_PRACTICE) }
            else -> navigate(LearningPage.TODAY)
        }
    }

    fun setQuery(query: String) {
        searchJob?.cancel()
        if (quick) speech.stop()
        val generation = ++searchGeneration
        mutable.update { it.copy(query = query, searchItems = emptyList(), localSearchItems = emptyList(), searchCursor = null, searchRelease = null, searching = query.isNotBlank(), word = if (quick) null else it.word, localEntry = if (quick) null else it.localEntry, quickMatchedForm = false, wordUnavailable = false, error = null, audioError = null) }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(300)
            val key = query.trim()
            try {
                val local = readLocal { localDictionary?.search(key) }.orEmpty()
                if (generation != searchGeneration) return@launch
                if (local.isNotEmpty()) {
                    mutable.update { it.copy(localSearchItems = local, searching = false) }
                    if (quick) {
                        val summary = local.first()
                        val exact = readLocal { localDictionary?.entry(summary.direction, key) }
                        val full = exact ?: readLocal { localDictionary?.entry(summary.direction, summary.headword) } ?: summary
                        val snapshot = readLocal { localLearningStore?.importEntry(full) }
                        if (generation != searchGeneration) return@launch
                        mutable.update { DictionaryFallbackPolicy.quickLocal(it, full).copy(word = snapshot, quickMatchedForm = exact != null && !full.headword.equals(key, ignoreCase = true)) }
                        if (snapshot != null) { historyStore.record(owner, snapshot); refreshHistory() }
                    }
                    return@launch
                }

                val page = try {
                    withTimeoutOrNull(DICTIONARY_SEARCH_TIMEOUT_MS) { store.search(key) }
                        ?: throw LearningException("DEADLINE_EXCEEDED")
                } catch (error: LearningException) {
                    val cached = readLocal { offlineSync?.published?.search(key) }.orEmpty()
                    if (!DictionaryFallbackPolicy.useLocalResult(error.code, cached.isNotEmpty())) throw error
                    if (generation != searchGeneration) return@launch
                    mutable.update { it.copy(searchItems = cached, searching = false) }
                    if (quick) showQuickWord(cached.first())
                    return@launch
                }
                if (generation != searchGeneration) return@launch
                mutable.update { it.copy(searchItems = page.items, searchCursor = page.cursor, searchRelease = page.releaseId, searching = false) }
                if (quick) page.items.firstOrNull()?.let { summary ->
                    val full = withTimeoutOrNull(DICTIONARY_SEARCH_TIMEOUT_MS) {
                        store.word(summary.id, summary.releaseId ?: page.releaseId)
                    } ?: throw LearningException("DEADLINE_EXCEEDED")
                    if (generation == searchGeneration) showQuickWord(full)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    private suspend fun <T> readLocal(read: suspend () -> T?): T? =
        try { read() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private suspend fun showQuickWord(word: Word) {
        mutable.update { DictionaryFallbackPolicy.quickCanonical(it, word) }
        historyStore.record(owner, word)
        refreshHistory()
    }

    private suspend fun cachedWord(id: String, release: String? = null, minimumVersion: Int = 0): Word? {
        // Bundled demo/preview content may have changed since the word was saved.
        if (store.isDemo && !id.startsWith("local:")) return null
        fun Word.matches() = version >= minimumVersion && (release == null || releaseId == release)
        return readLocal { offlineSync?.published?.word(id) }?.takeIf { it.matches() }
            ?: readLocal { localLearningStore?.word(id) }?.takeIf { it.matches() }
    }

    fun openLocalEntry(entry: LocalDictionaryEntry, from: LearningPage = state.value.page) {
        speech.stop()
        val generation = ++detailGeneration
        ++connectionGeneration
        detailBackStack.clear()
        mutable.update { it.copy(page = LearningPage.DETAIL, previousPage = from, word = null, localEntry = entry, connections = emptyList(), connectionsLoading = false, wordUnavailable = false, error = null, audioError = null) }
        viewModelScope.launch {
            try {
                val full = try { localDictionary?.entry(entry.direction, entry.headword) ?: entry }
                    catch (e: Exception) { if (e is CancellationException) throw e; entry }
                val snapshot = localLearningStore?.importEntry(full)
                if (generation == detailGeneration && state.value.page == LearningPage.DETAIL && state.value.localEntry?.key == entry.key) {
                    mutable.update { it.copy(localEntry = full, word = snapshot) }
                    if (snapshot != null) { historyStore.record(owner, snapshot); refreshHistory() }
                }
            } catch (e: Exception) { if (e is CancellationException) throw e; fail(e) }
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
                val page = withTimeoutOrNull(DICTIONARY_SEARCH_TIMEOUT_MS) {
                    store.search(uiState.query.trim(), cursor, uiState.searchRelease)
                } ?: throw LearningException("DEADLINE_EXCEEDED")
                if (generation == searchGeneration) mutable.update { it.copy(searchItems = it.searchItems + page.items, searchCursor = page.cursor, searchRelease = page.releaseId ?: it.searchRelease, searching = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == searchGeneration) fail(e, searching = true)
            }
        }
    }

    fun openWord(word: Word, from: LearningPage = state.value.page) {
        if (word.id.startsWith("local:")) {
            val generation = ++detailGeneration
            viewModelScope.launch {
                try {
                    val original = localLearningStore?.originalEntry(word.id)
                    if (generation != detailGeneration || state.value.page != from) return@launch
                    if (original != null) openLocalEntry(original, from)
                    else openSnapshot(word, from)
                } catch (e: Exception) { fail(e) }
            }
            return
        }
        openSnapshot(word, from)
    }

    private fun openSnapshot(word: Word, from: LearningPage, resolved: Boolean = false) {
        speech.stop()
        val generation = ++detailGeneration
        if (from == LearningPage.DETAIL) state.value.word?.let { detailBackStack.add(it) } else detailBackStack.clear()
        mutable.update { it.copy(page = LearningPage.DETAIL, previousPage = if (from == LearningPage.DETAIL) it.previousPage else from, word = word, localEntry = null, wordUnavailable = false, relation = ConnectionType.SYNONYM, connections = emptyList(), connectionsLoading = true, error = null, audioError = null) }
        viewModelScope.launch {
            val release = word.releaseId.takeUnless { from == LearningPage.SAVED || from == LearningPage.DUE }
            val cached = if (resolved) word else cachedWord(word.id, release, word.version)
            if (generation != detailGeneration) return@launch
            try {
                val full = cached ?: wordStore(word.id).word(word.id, release)
                if (generation != detailGeneration) return@launch
                mutable.update { if (it.word?.id == word.id) it.copy(word = full) else it }
                historyStore.record(owner, full)
                refreshHistory()
                loadConnections(ConnectionType.SYNONYM)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == detailGeneration) {
                    val code = (e as? LearningException)?.code
                    val hasSnapshot = cached != null || word.meanings.isNotEmpty()
                    val retiredSavedWord = (from == LearningPage.SAVED || from == LearningPage.DUE) &&
                        hasSnapshot && code in setOf("WORD_NOT_FOUND", "WORD_UNAVAILABLE")
                    if (retiredSavedWord || DictionaryFallbackPolicy.useLocalResult(code, hasSnapshot)) {
                        mutable.update { it.copy(connectionsLoading = false) }
                        historyStore.record(owner, state.value.word ?: word)
                        refreshHistory()
                        return@launch
                    }
                    val unavailable = code in setOf("RELEASE_UNAVAILABLE", "WORD_NOT_FOUND", "WORD_UNAVAILABLE", "NOT_FOUND")
                    mutable.update { it.copy(connectionsLoading = false, wordUnavailable = unavailable) }
                    if (unavailable) mutable.update { it.copy(error = "Mục từ không còn khả dụng. Hãy tra cứu lại.") } else fail(e)
                }
            }
        }
    }

    fun openWordId(id: String, from: LearningPage = state.value.page) {
        viewModelScope.launch {
            mutable.update { it.copy(busy = true, error = null) }
            try {
                val word = cachedWord(id) ?: wordStore(id).word(id)
                if (id.startsWith("local:")) openWord(word, from) else openSnapshot(word, from, resolved = true)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun loadConnections(type: ConnectionType) {
        val word = state.value.word ?: return
        val generation = ++connectionGeneration
        mutable.update { it.copy(relation = type, connections = emptyList(), connectionsLoading = true) }
        viewModelScope.launch {
            try {
                val result = wordStore(word.id).connections(word, type)
                if (generation == connectionGeneration && state.value.word?.id == word.id) mutable.update { it.copy(connections = result, connectionsLoading = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == connectionGeneration) {
                    mutable.update { it.copy(connectionsLoading = false) }
                    if (!DictionaryFallbackPolicy.useLocalResult((e as? LearningException)?.code, word.meanings.isNotEmpty())) fail(e)
                }
            }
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
            ConfirmAction.END_REVIEW_PRACTICE -> finishReviewPractice()
        }
    }

    fun loadDecks() {
        if (deckLoadJob?.isActive == true) return
        deckLoadJob = viewModelScope.launch {
            mutable.update { it.copy(decksLoading = true, decksError = null) }
            val decks = try {
                if (!state.value.decksLoaded) {
                    store.cachedDecks()?.let { cached ->
                        mutable.update { it.copy(decks = cached, decksLoaded = true) }
                    }
                }
                val refreshed = withTimeoutOrNull(12_000) { store.decks() }
                    ?: throw LearningException("DEADLINE_EXCEEDED")
                mutable.update { it.copy(decks = refreshed, decksLoaded = true, deckProgress = emptyMap()) }
                refreshed
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mutable.update { it.copy(decksError = userMessage(e), authRequired = it.authRequired || isAuth(e)) }
                return@launch
            } finally {
                mutable.update { it.copy(decksLoading = false) }
            }
            decks.forEach { deck ->
                launch {
                    try {
                        val progress = store.deckProgress(deck)
                        mutable.update { it.copy(deckProgress = it.deckProgress + (deck.id to progress)) }
                    } catch (e: Exception) { if (e is CancellationException) throw e }
                }
            }
        }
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

    fun refreshSaved(quiet: Boolean = false) = viewModelScope.launch {
        val generation = ++savedGeneration
        val selected = activeStore()
        if (!quiet) mutable.update { it.copy(busy = true, error = null) }
        try {
            val page = selected.saved()
            val count = selected.savedCount()
            val items = latestWords(page.items)
            if (generation == savedGeneration) mutable.update {
                it.copy(saved = items, savedCursor = page.cursor, savedCount = count,
                    savedWordIds = it.savedWordIds + items.map { saved -> saved.wordId }, savedLoaded = true)
            }
        } catch (e: Exception) { if (e is CancellationException) throw e; if (!quiet && generation == savedGeneration) fail(e) }
        finally { if (!quiet && generation == savedGeneration) mutable.update { it.copy(busy = false) } }
    }

    fun refreshSavedDue() = viewModelScope.launch {
        mutable.update { it.copy(due = null) }
        try { val due = activeStore().due(); mutable.update { it.copy(due = due) } }
        catch (e: Exception) { if (e is CancellationException) throw e }
    }

    private suspend fun latestWords(items: List<SavedWord>): List<SavedWord> = items.map { item ->
        val latest = offlineSync?.published?.word(item.wordId)
        if (latest != null && latest.version >= (item.word?.version ?: 0)) item.copy(word = latest, available = true) else item
    }

    fun moreSaved() {
        val cursor = state.value.savedCursor ?: return
        if (state.value.busy) return
        val generation = ++savedGeneration
        val selected = activeStore()
        viewModelScope.launch {
            mutable.update { it.copy(busy = true) }
            try {
                val page = selected.saved(cursor)
                val items = latestWords(page.items)
                if (generation == savedGeneration) mutable.update { it.copy(saved = (it.saved + items).distinctBy(SavedWord::wordId), savedCursor = page.cursor, savedWordIds = it.savedWordIds + items.map { saved -> saved.wordId }) }
            } catch (e: Exception) { if (e is CancellationException) throw e; if (generation == savedGeneration) fail(e) }
            finally { if (generation == savedGeneration) mutable.update { it.copy(busy = false) } }
        }
    }
    fun saveLocalEntry(entry: LocalDictionaryEntry) = viewModelScope.launch {
        val local = localLearningStore ?: return@launch
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        try {
            val full = try { localDictionary?.entry(entry.direction, entry.headword) ?: entry }
                catch (e: Exception) { if (e is CancellationException) throw e; entry }
            val word = offlineSync?.published?.resolveLegacy(full) ?: local.importEntry(full)
            local.save(word, UUID.randomUUID().toString())
            mutable.update { it.copy(word = word, localEntry = full, savedWordIds = it.savedWordIds + word.id, notice = "Đã lưu ${word.spelling}") }
            refreshLocalMembership()
            syncVocabulary()
        } catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun saveWord(word: Word, origin: String = "DICTIONARY") = viewModelScope.launch {
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        val studyId = state.value.session?.id.takeIf { origin == "FLASHCARD" }
        val key = "save:${word.id}:$origin:${studyId.orEmpty()}"
        val command = saveCommands.getOrPut(key) { SaveCommand(word, origin, studyId, UUID.randomUUID().toString()) }
        try {
            activeStore().save(command.word, command.id, command.origin, command.studyId)
            saveCommands.remove(key)
            mutable.update { it.copy(notice = "Đã lưu ${command.word.spelling}", pendingSave = null, authRequired = false, savedWordIds = it.savedWordIds + command.word.id, savedCount = if (command.word.id in it.savedWordIds) it.savedCount else it.savedCount?.plus(1)) }
            if (state.value.page == LearningPage.SAVED) refreshSaved()
            refreshLocalMembership()
            syncVocabulary()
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
            try {
                activeStore().remove(target, command)
                operationIds.remove(key)
                mutable.update { it.copy(saved = it.saved.filterNot { saved -> saved.wordId == target.wordId }, savedWordIds = it.savedWordIds - target.wordId, savedCount = it.savedCount?.minus(1), due = it.due?.let { page -> page.copy(items = page.items.filterNot { due -> due.word.id == target.wordId }) }) }
                refreshSaved()
                refreshLocalMembership()
                syncVocabulary()
            }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun loadDue(quiet: Boolean = false) = viewModelScope.launch {
        val selected = activeStore()
        if (!quiet) mutable.update { it.copy(due = null, busy = true, error = null) }
        try { val due = selected.due(); mutable.update { it.copy(due = due) } }
        catch (e: Exception) { if (e is CancellationException) throw e; if (!quiet) fail(e) }
        finally { if (!quiet) mutable.update { it.copy(busy = false) } }
    }
    fun startDeck(mode: String, wordId: String? = null) {
        val deck = state.value.deck ?: return
        start(StudySource(deck.id, deck.revisionId), mode, wordId)
    }
    fun startSaved(mode: String = "CONTINUE", wordId: String? = null) = start(StudySource(), mode, wordId)

    internal fun startTopic(
        topicId: String,
        releaseId: String,
        words: List<Word>,
        reviewOnly: Boolean = false,
        loadMore: suspend (Set<String>, Int) -> List<Word>,
    ) = viewModelScope.launch {
        val local = localLearningStore ?: return@launch
        if (state.value.busy || state.value.page != LearningPage.TOPIC) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        try {
            val session = local.startTopic(topicId, releaseId, words)
            if (state.value.page == LearningPage.TOPIC) {
                enterSession(session)
                loadTopicWords = loadMore
                reviewTopicOnly = reviewOnly
            }
        } catch (e: Exception) {
            fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }
    private fun start(source: StudySource, mode: String, wordId: String?) = viewModelScope.launch {
        if (state.value.busy) return@launch
        val selected = if (source.deckId == null) activeStore() else store
        mutable.update { it.copy(busy = true, error = null) }
        val key = "start:${selected === localLearningStore}:${source.deckId}:${source.revisionId}:$mode:$wordId"
        val command = operationIds.getOrPut(key) { UUID.randomUUID().toString() }
        try { val session = selected.start(source, mode, wordId, command); enterSession(session); operationIds.remove(key) }
        catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun startReview() = viewModelScope.launch {
        if (state.value.busy) return@launch
        val selected = activeStore()
        mutable.update { it.copy(busy = true, error = null) }
        val key = "review:${selected === localLearningStore}"
        val command = operationIds.getOrPut(key) { UUID.randomUUID().toString() }
        try { val session = selected.startReview(command); enterSession(session); operationIds.remove(key) }
        catch (e: Exception) { fail(e) }
        finally { mutable.update { it.copy(busy = false) } }
    }
    fun startRecommendedSession(recommended: RecommendedSession) {
        val words = recommended.toWords()
        if (words.isEmpty() || state.value.busy) return
        recommendedRatings.clear()
        activeRecommendedSession = recommended
        val session = StudySession(
            id = "$RECOMMENDED_SESSION_PREFIX${recommended.id}",
            srs = false,
            source = StudySource(),
            words = words,
        )
        enterSession(session)
    }

    private fun enterSession(session: StudySession) {
        cancelTopicLoading()
        topicRememberedStreak = 0
        topicRatedMeanings.clear()
        loadTopicWords = null
        reviewTopicOnly = false
        speech.stop(); ratingCommand = null; endCommandId = null
        completedReviewFlashcards = false
        if (!isRecommendedSession(session.id)) {
            recommendedRatings.clear()
            activeRecommendedSession = null
        }
        reviewPractice = null
        mutable.update { it.copy(page = LearningPage.STUDY, session = session, studyIndex = 0, flipped = false, revealedOnce = false, result = null, pendingRating = null, conflict = false, awaitingResult = false, loadingTopicWords = false, topicWordsError = null, notice = null) }
        autoReadCurrent()
    }
    fun flip() { mutable.update { it.copy(flipped = !it.flipped, revealedOnce = it.revealedOnce || !it.flipped) } }
    fun setAutoRead(enabled: Boolean) { mutable.update { it.copy(autoRead = enabled) } }
    private fun autoReadCurrent() { val uiState = state.value; if (uiState.autoRead && uiState.session?.srs == false) uiState.session?.words?.getOrNull(uiState.studyIndex)?.let { speak(it, uiState.britishAccent) } }
    fun setDefaultAccent(british: Boolean) { mutable.update { it.copy(britishAccent = british, audioError = null) } }
    fun speak(word: Word, british: Boolean, slow: Boolean = false) {
        mutable.update { it.copy(audioError = null) }
        speech.speak(word, british, slow) { message -> mutable.update { it.copy(audioError = message) } }
    }
    fun stopSpeech() = speech.stop()

    fun rate(choice: RatingChoice) {
        val uiState = state.value
        val session = uiState.session ?: return
        val word = session.words.getOrNull(uiState.studyIndex) ?: return
        if (!uiState.revealedOnce || uiState.busy || uiState.conflict || uiState.awaitingResult || (ratingCommand != null && ratingCommand?.choice != choice)) return
        if (isRecommendedSession(session.id)) {
            recommendedRatings[word.id] = choice
            mutable.update { it.copy(ratingFeedbackVersion = it.ratingFeedbackVersion + 1) }
            val nextIndex = uiState.studyIndex + 1
            if (nextIndex >= session.words.size) {
                finishRecommendedSession(session)
            } else {
                speech.stop()
                mutable.update { it.copy(studyIndex = nextIndex, flipped = false, revealedOnce = false, pendingRating = null, notice = null) }
                autoReadCurrent()
            }
            return
        }
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            var ratingAccepted = false
            try {
                val request = if (ratingCommand?.wordId != word.id || ratingCommand?.choice != choice) {
                    RatingRequest(session.id, word.id, choice, UUID.randomUUID().toString(), sessionStore(session.id).ratingContext(session.id, word.id))
                } else ratingCommand!!
                ratingCommand = request
                mutable.update { it.copy(pendingRating = request, conflict = false) }
                val receipt = sessionStore(session.id).rate(request)
                ratingAccepted = true
                ratingCommand = null
                if (session.source.isTopic && !reviewTopicOnly) {
                    val meaningId = word.meanings.singleOrNull()?.id
                    if (meaningId != null) {
                        if (choice == RatingChoice.NOT_REMEMBERED) topicRememberedStreak = 0
                        else if (topicRatedMeanings.add(meaningId)) topicRememberedStreak++
                    }
                }
                if (choice == RatingChoice.NOT_REMEMBERED && !session.srs) {
                    mutable.update { it.copy(savedWordIds = it.savedWordIds + word.id, savedCount = if (word.id in it.savedWordIds) it.savedCount else it.savedCount?.plus(1)) }
                    syncVocabulary()
                }
                mutable.update { it.copy(pendingRating = null, ratingFeedbackVersion = it.ratingFeedbackVersion + 1) }
                if (session.source.isTopic && !reviewTopicOnly) {
                    val nextIndex = uiState.studyIndex + 1
                    val active = checkNotNull(state.value.session)
                    showNextCard(active, nextIndex)
                    if (active.words.size - nextIndex <= TOPIC_REFILL_REMAINING) {
                        requestMoreTopicWords(active)
                    }
                } else if (receipt.completed) {
                    completedReviewFlashcards = session.srs
                    mutable.update { it.copy(awaitingResult = true) }
                    finishSession(session)
                } else {
                    val nextIndex = if (reviewTopicOnly) uiState.studyIndex + 1 else receipt.nextWordId?.let { id -> session.words.indexOfFirst { it.id == id } }
                            ?.takeIf { it >= 0 } ?: (uiState.studyIndex + 1)
                    if (nextIndex >= session.words.size) {
                        completedReviewFlashcards = session.srs
                        mutable.update { it.copy(awaitingResult = true) }
                        finishSession(session)
                    } else {
                        showNextCard(session, nextIndex)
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
    private fun showNextCard(session: StudySession, index: Int) {
        speech.stop()
        mutable.update {
            it.copy(session = session, studyIndex = index, flipped = false, revealedOnce = false, pendingRating = null, notice = null)
        }
        autoReadCurrent()
    }

    private suspend fun extendTopicSession(session: StudySession, earlyRememberedStreak: Int) {
        val load = checkNotNull(loadTopicWords)
        val seenMeanings = session.words.mapNotNullTo(mutableSetOf()) { it.meanings.singleOrNull()?.id }
        val words = withTimeoutOrNull(12_000) { load(seenMeanings, earlyRememberedStreak) }
            ?: throw LearningException("DEADLINE_EXCEEDED")
        if (words.isEmpty()) return

        val updated = checkNotNull(localLearningStore).appendTopicWords(session.id, words)
        val current = state.value
        if (current.page != LearningPage.STUDY || current.session?.id != session.id || current.awaitingResult) return
        if (updated.words.size == session.words.size) return

        // A rating can finish while the next batch is being downloaded. Keep the
        // current index and face when extending the session behind that card.
        val wasWaiting = current.studyIndex >= session.words.size
        val added = updated.words.size - session.words.size
        mutable.update { it.copy(session = updated, notice = "Đã thêm $added từ vào chủ đề") }
        if (wasWaiting) autoReadCurrent()
    }

    fun retryTopicWords() {
        val current = state.value
        val session = current.session ?: return
        if (current.page != LearningPage.STUDY || current.busy || current.awaitingResult ||
            !session.source.isTopic || current.studyIndex < session.words.size
        ) return
        requestMoreTopicWords(session, retry = true)
    }

    private fun requestMoreTopicWords(session: StudySession, retry: Boolean = false) {
        if (topicExtensionJob?.isActive == true) return
        val atEnd = state.value.studyIndex >= session.words.size
        if (!retry && lastTopicRefillSize == session.words.size && (!atEnd || topicRefillTriedAtEnd)) return
        lastTopicRefillSize = session.words.size
        topicRefillTriedAtEnd = atEnd
        val earlyTrialStreak = if (!retry && !atEnd) topicRememberedStreak else 0
        mutable.update { it.copy(loadingTopicWords = true, topicWordsError = null) }
        topicExtensionJob = viewModelScope.launch {
            try {
                extendTopicSession(session, earlyTrialStreak)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(topicWordsError = userMessage(e)) }
            } finally {
                mutable.update { it.copy(loadingTopicWords = false) }
            }
        }
    }

    private fun cancelTopicLoading() {
        topicExtensionJob?.cancel()
        topicExtensionJob = null
        lastTopicRefillSize = null
        topicRefillTriedAtEnd = false
    }

    fun retryRating() { state.value.pendingRating?.let { rate(it.choice) } }
    fun resolveConflict() { if (state.value.conflict) endSession() }
    fun endSession() {
        val session = state.value.session ?: return
        if (state.value.busy) return
        speech.stop()
        cancelTopicLoading()
        mutable.update { it.copy(busy = true, awaitingResult = true, loadingTopicWords = false, error = null) }
        viewModelScope.launch {
            try { finishSession(session) }
            catch (e: Exception) { fail(e) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    private suspend fun finishSession(session: StudySession) {
        if (isRecommendedSession(session.id)) {
            finishRecommendedSession(session)
            return
        }
        val command = endCommandId ?: UUID.randomUUID().toString().also { endCommandId = it }
        val result = sessionStore(session.id).end(session.id, command)
        loadTopicWords = null
        if (completedReviewFlashcards && result.rated == session.words.size && session.words.isNotEmpty()) {
            speech.stop()
            val british = state.value.britishAccent
            val hasVoice = speech.configuration(british, false) != null || speech.configuration(!british, false) != null
            reviewPractice = ReviewPractice(session.words, canListen = hasVoice)
        }
        val page = if (reviewPractice != null) LearningPage.REVIEW_PRACTICE else LearningPage.RESULT
        var feedbackDelta = 0
        if (session.srs && reviewPractice == null && result.rated > 0) {
            recordSrsOutcome(session, result, practiceMissedIds = emptyList())
            feedbackDelta = 1
        }
        mutable.update {
            it.copy(
                page = page,
                result = result,
                pendingRating = null,
                awaitingResult = false,
                audioError = null,
                adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta,
            )
        }
    }

    internal fun advanceReviewPractice() {
        val practice = reviewPractice ?: return
        if (state.value.page != LearningPage.REVIEW_PRACTICE || !practice.roundComplete) return
        if (practice.lastRound) {
            finishReviewPractice()
        } else {
            speech.stop()
            mutable.update { it.copy(audioError = null) }
            practice.advance()
        }
    }

    private fun finishReviewPractice() {
        speech.stop()
        val session = state.value.session
        val result = state.value.result
        val missed = reviewPractice?.result()?.needsPractice.orEmpty()
        var feedbackDelta = 0
        if (session != null && session.srs && result != null && (result.rated > 0 || missed.isNotEmpty())) {
            recordSrsOutcome(session, result, practiceMissedIds = missed)
            feedbackDelta = 1
        }
        mutable.update {
            it.copy(
                page = LearningPage.RESULT,
                audioError = null,
                adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta,
            )
        }
    }

    fun flushTopicStudy() {
        val sync = topicStudySync ?: return
        viewModelScope.launch {
            try { sync.flush() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Pending batches stay in outbox until connectivity returns. */ }
        }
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
    private fun finishRecommendedSession(session: StudySession) {
        speech.stop()
        val now = System.currentTimeMillis()
        val remembered = recommendedRatings.values.count { it == RatingChoice.REMEMBERED }
        val notRemembered = recommendedRatings.values.count { it == RatingChoice.NOT_REMEMBERED }
        val rememberedIds = session.words.map(Word::id).filter { recommendedRatings[it] == RatingChoice.REMEMBERED }
        val forgotten = session.words.map(Word::id).filter { recommendedRatings[it] == RatingChoice.NOT_REMEMBERED }
        val result = StudyResult(
            sessionId = session.id,
            planned = session.words.size,
            rated = recommendedRatings.size,
            remembered = remembered,
            notRemembered = notRemembered,
            unrated = (session.words.size - recommendedRatings.size).coerceAtLeast(0),
            forgottenWordIds = forgotten,
        )
        val priorSnapshot = adaptiveFeedback?.snapshot(owner)
        val recommendedMeta = activeRecommendedSession
        var feedbackDelta = 0
        if (recommendedRatings.isNotEmpty()) {
            val meaningIds = session.words.mapNotNull { it.meanings.firstOrNull()?.id }
            adaptiveFeedback?.record(
                owner,
                SessionOutcomeRecord(
                    sessionId = session.id,
                    sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                    modelVersion = recommendedMeta?.releaseId?.ifBlank { "sample-v1" } ?: "sample-v1",
                    topicId = recommendedMeta?.topicId,
                    level = recommendedMeta?.effectiveLevel ?: recommendedMeta?.level,
                    deliveredWordIds = session.words.map(Word::id),
                    deliveredMeaningIds = meaningIds,
                    rememberedWordIds = rememberedIds,
                    forgottenWordIds = forgotten,
                    completedAtMillis = now,
                ),
            )
            enqueueRemoteTopicStudy(
                recommended = recommendedMeta,
                words = session.words,
                learnedMeaningIds = priorSnapshot?.learnedMeaningIds.orEmpty(),
                nowMillis = now,
            )
            feedbackDelta = 1
        }
        mutable.update {
            it.copy(
                page = LearningPage.RESULT,
                result = result,
                pendingRating = null,
                awaitingResult = false,
                audioError = null,
                adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta,
            )
        }
    }

    private fun recordSrsOutcome(
        session: StudySession,
        result: StudyResult,
        practiceMissedIds: List<String>,
    ) {
        val feedback = adaptiveFeedback ?: return
        val forgottenSet = result.forgottenWordIds.toSet()
        val deliveredIds = session.words.map(Word::id)
        val rememberedIds = deliveredIds.filterNot { it in forgottenSet }
        feedback.record(
            owner,
            SessionOutcomeRecord(
                sessionId = session.id,
                sourceType = AdaptiveSessionSourceType.SRS_REVIEW,
                modelVersion = "srs",
                deliveredWordIds = deliveredIds,
                deliveredMeaningIds = session.words.mapNotNull { it.meanings.firstOrNull()?.id },
                rememberedWordIds = rememberedIds,
                forgottenWordIds = result.forgottenWordIds,
                practiceMissedWordIds = practiceMissedIds,
                completedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    private fun enqueueRemoteTopicStudy(
        recommended: RecommendedSession?,
        words: List<Word>,
        learnedMeaningIds: Set<String>,
        nowMillis: Long,
    ) {
        val outbox = topicStudyOutbox ?: return
        if (recommended == null) return
        if (recommended.releaseId.isBlank() || recommended.releaseId == SampleDictionary.releaseId) return

        val occurredAtIso = Instant.ofEpochMilli(nowMillis).toString()
        val attempts = words.mapNotNull { word ->
            val choice = recommendedRatings[word.id] ?: return@mapNotNull null
            val meaningId = word.meanings.firstOrNull()?.id ?: return@mapNotNull null
            val outcome = if (meaningId !in learnedMeaningIds) {
                TopicStudyOutcome.LEARNED
            } else if (choice == RatingChoice.REMEMBERED) {
                TopicStudyOutcome.REMEMBERED
            } else {
                TopicStudyOutcome.NOT_REMEMBERED
            }
            TopicStudyAttempt(meaningId = meaningId, outcome = outcome, occurredAtIso = occurredAtIso)
        }.take(30)
        if (attempts.isEmpty()) return

        outbox.enqueue(
            owner,
            PendingTopicStudyBatch(
                commandId = UUID.randomUUID().toString(),
                releaseId = recommended.releaseId,
                topicId = recommended.topicId,
                attempts = attempts,
                createdAtMillis = nowMillis,
            ),
        )
        flushTopicStudy()
    }

    override fun onCleared() { searchJob?.cancel(); speech.stop(); super.onCleared() }

    private companion object {
        const val RECOMMENDED_SESSION_PREFIX = "recommended-session:"
    }
}

class LearningViewModelFactory(
    private val store: LearningStore,
    private val history: HistoryStore,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val initialQuery: String?,
    private val quick: Boolean,
    private val localDictionary: LocalDictionaryReader? = null,
    private val localLearningStore: LocalLearningStore? = null,
    private val offlineSync: OfflineLearningSync? = null,
    private val adaptiveFeedback: AdaptiveFeedbackStore? = null,
    private val topicStudyOutbox: TopicStudyOutbox? = null,
    private val topicStudySync: TopicStudySync? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = LearningViewModel(
        store,
        history,
        speech,
        owner,
        initialQuery,
        quick,
        localDictionary,
        localLearningStore,
        offlineSync,
        adaptiveFeedback,
        topicStudyOutbox,
        topicStudySync,
    ) as T
}
