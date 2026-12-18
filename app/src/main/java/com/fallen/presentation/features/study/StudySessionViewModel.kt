package com.fallen.presentation.features.study

import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fallen.domain.model.AdaptiveSessionSourceType
import com.fallen.domain.model.Deck
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.SavedWord
import com.fallen.domain.model.SAMPLE_RELEASE_ID
import com.fallen.domain.model.SessionOutcomeRecord
import com.fallen.domain.model.StudyResult
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import com.fallen.domain.model.Word
import com.fallen.domain.model.isTopic
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.TopicStudyOutbox
import com.fallen.domain.port.TopicStudyUploader
import com.fallen.presentation.features.learning.ConfirmAction
import com.fallen.presentation.features.learning.SavedWords
import com.fallen.presentation.features.learning.isAuthRequired
import com.fallen.presentation.features.learning.isConflict
import com.fallen.presentation.features.learning.userMessage
import com.fallen.presentation.features.practice.ReviewPractice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

/** Where a study session is: rating flashcards, the practice games after a review, or the result. */
enum class StudyPhase { NONE, STUDYING, PRACTICE, RESULT }

data class StudyUiState(
    val phase: StudyPhase = StudyPhase.NONE,
    val session: StudySession? = null,
    val studyIndex: Int = 0,
    val studyVocabularyRevision: Int = 0,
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
    val savedWordIds: Set<String> = emptySet(),
    val busy: Boolean = false,
    val error: String? = null,
    val audioError: String? = null,
    val notice: String? = null,
    val authRequired: Boolean = false,
    val conflict: Boolean = false,
    val pendingRating: RatingRequest? = null,
    val confirm: ConfirmAction? = null,
    val studyRemovalName: String? = null,
)

/** One flashcard session at a time: starting it, rating each card, and its result. */
class StudySessionViewModel internal constructor(
    private val savedWords: SavedWords,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val adaptiveFeedback: AdaptiveFeedbackStore? = null,
    private val topicStudyOutbox: TopicStudyOutbox? = null,
    private val topicStudySync: TopicStudyUploader? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(StudyUiState())
    val state = mutable.asStateFlow()
    private val store: LearningStore get() = savedWords.remote
    private val local get() = savedWords.local
    private var removalTarget: SavedWord? = null
    private var ratingCommand: RatingRequest? = null
    private var endCommandId: String? = null
    private var completedReviewFlashcards = false
    private var reviewTopicOnly = false
    private var topicRefill: TopicSessionRefill? = null
    private val recommendedRatings = linkedMapOf<String, RatingChoice>()
    private var activeRecommendedSession: RecommendedSession? = null
    private val startCommands = mutableMapOf<String, String>()
    internal var reviewPractice: ReviewPractice? = null
        private set

    init {
        viewModelScope.launch { savedWords.state.collect { saved -> mutable.update { it.copy(savedWordIds = saved.ids) } } }
        viewModelScope.launch {
            savedWords.state.map { it.revision }.distinctUntilChanged().drop(1).collect {
                mutable.update { it.copy(studyVocabularyRevision = it.studyVocabularyRevision + 1) }
            }
        }
    }

    private fun sessionStore(id: String): LearningStore =
        if (id.startsWith("local-session:")) local ?: error("Local learning unavailable") else store

    internal fun isRecommendedSession(id: String) = id.startsWith(RECOMMENDED_SESSION_PREFIX)

    fun startDeck(deck: Deck, mode: String, wordId: String? = null, onStarted: () -> Unit = {}) =
        start(StudySource(deck.id, deck.revisionId), mode, wordId, onStarted)

    fun startSaved(mode: String = "CONTINUE", wordId: String? = null, onStarted: () -> Unit = {}) =
        start(StudySource(), mode, wordId, onStarted)

    /**
     * Starts a rolling topic lesson on the device. Unless [reviewOnly], the session asks [loadMore]
     * for further words as the learner nears the end.
     */
    internal fun startTopic(
        topicId: String,
        releaseId: String,
        words: List<Word>,
        reviewOnly: Boolean = false,
        onStarted: () -> Unit = {},
        loadMore: suspend (Set<String>) -> List<Word>,
    ) = viewModelScope.launch {
        val local = local ?: return@launch
        if (state.value.busy) return@launch
        mutable.update { it.copy(busy = true, error = null) }
        try {
            val session = local.startTopic(topicId, releaseId, words)
            enterSession(session)
            reviewTopicOnly = reviewOnly
            if (!reviewOnly) {
                topicRefill = TopicSessionRefill(viewModelScope, local, loadMore) { update -> applyTopicRefill(session.id, update) }
            }
            onStarted()
        } catch (e: Exception) {
            fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }

    private fun start(source: StudySource, mode: String, wordId: String?, onStarted: () -> Unit) = viewModelScope.launch {
        if (state.value.busy) return@launch
        val selected = if (source.deckId == null) savedWords.active else store
        mutable.update { it.copy(busy = true, error = null) }
        val key = "start:${selected === local}:${source.deckId}:${source.revisionId}:$mode:$wordId"
        val command = startCommands.getOrPut(key) { UUID.randomUUID().toString() }
        try {
            val session = selected.start(source, mode, wordId, command)
            enterSession(session)
            startCommands.remove(key)
            onStarted()
        } catch (e: Exception) {
            fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }

    fun startReview(onStarted: () -> Unit = {}) = viewModelScope.launch {
        if (state.value.busy) return@launch
        val selected = savedWords.active
        mutable.update { it.copy(busy = true, error = null) }
        val key = "review:${selected === local}"
        val command = startCommands.getOrPut(key) { UUID.randomUUID().toString() }
        try {
            val session = selected.startReview(command)
            enterSession(session)
            startCommands.remove(key)
            onStarted()
        } catch (e: Exception) {
            fail(e)
        } finally {
            mutable.update { it.copy(busy = false) }
        }
    }

    /** Studies a recommended set in memory; ratings are kept for the adaptive model, not the review schedule. */
    fun startRecommendedSession(recommended: RecommendedSession, onStarted: () -> Unit = {}) {
        val words = recommended.toWords()
        if (words.isEmpty() || state.value.busy) return
        recommendedRatings.clear()
        activeRecommendedSession = recommended
        enterSession(StudySession(id = "$RECOMMENDED_SESSION_PREFIX${recommended.id}", srs = false, source = StudySource(), words = words))
        onStarted()
    }

    private fun enterSession(session: StudySession) {
        closeTopicRefill()
        reviewTopicOnly = false
        speech.stop()
        ratingCommand = null
        endCommandId = null
        completedReviewFlashcards = false
        if (!isRecommendedSession(session.id)) {
            recommendedRatings.clear()
            activeRecommendedSession = null
        }
        reviewPractice = null
        mutable.update {
            it.copy(
                phase = StudyPhase.STUDYING, session = session, studyIndex = 0, flipped = false, revealedOnce = false,
                result = null, pendingRating = null, conflict = false, awaitingResult = false, loadingTopicWords = false,
                topicWordsError = null, notice = null, error = null,
            )
        }
        rememberDisplayedCard(session, 0)
        autoReadCurrent()
    }

    private fun rememberDisplayedCard(session: StudySession, index: Int) {
        val meanings = session.words.getOrNull(index)?.meanings ?: return
        adaptiveFeedback?.recordEncountered(owner, meanings.map { it.id })
    }

    fun flip() = mutable.update { it.copy(flipped = !it.flipped, revealedOnce = it.revealedOnce || !it.flipped) }
    fun setAutoRead(enabled: Boolean) = mutable.update { it.copy(autoRead = enabled) }
    fun setDefaultAccent(british: Boolean) = mutable.update { it.copy(britishAccent = british, audioError = null) }

    private fun autoReadCurrent() {
        val uiState = state.value
        if (uiState.autoRead && uiState.session?.srs == false) {
            uiState.session.words.getOrNull(uiState.studyIndex)?.let { speak(it, uiState.britishAccent) }
        }
    }

    fun speak(word: Word, british: Boolean, slow: Boolean = false) {
        mutable.update { it.copy(audioError = null) }
        speech.speak(word, british, slow) { message -> mutable.update { it.copy(audioError = message) } }
    }

    fun stopSpeech() = speech.stop()

    internal fun supportsStudyBookmark(session: StudySession): Boolean =
        !session.srs || (local != null && session.id.startsWith("local-session:"))

    internal suspend fun isStudyWordSaved(wordId: String): Boolean = savedWords.savedWord(wordId) != null

    private fun StudyUiState.canChangeStudyWord(sessionId: String, wordId: String): Boolean =
        phase == StudyPhase.STUDYING && !busy && !conflict && !awaitingResult && pendingRating == null &&
            session?.id == sessionId && session.words.getOrNull(studyIndex)?.id == wordId

    /** Saves the word on the current card, or asks before removing it if it is already saved. */
    internal fun toggleStudyWord(sessionId: String, word: Word, saved: Boolean) {
        val current = state.value
        if (current.confirm != null || !current.canChangeStudyWord(sessionId, word.id)) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                if (!saved) {
                    savedWords.save(word, "FLASHCARD", sessionId)
                    mutable.update { it.copy(authRequired = false) }
                    return@launch
                }
                val target = savedWords.savedWord(word.id)
                if (target == null) {
                    savedWords.refreshMembership()
                    mutable.update { it.copy(studyVocabularyRevision = it.studyVocabularyRevision + 1) }
                    return@launch
                }
                val latest = state.value
                if (latest.phase == StudyPhase.STUDYING && latest.session?.id == sessionId &&
                    latest.session.words.getOrNull(latest.studyIndex)?.id == word.id && latest.confirm == null
                ) {
                    removalTarget = target
                    mutable.update { it.copy(confirm = ConfirmAction.REMOVE_STUDY_WORD, studyRemovalName = word.spelling) }
                }
            } catch (e: Exception) {
                if (!saved && e.isAuthRequired()) mutable.update { it.copy(authRequired = true, notice = "Đăng nhập để lưu từ") }
                else fail(e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun removeStudyWord(target: SavedWord, study: StudySession) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val updatedReview = savedWords.remove(target, study.takeIf { it.srs })
                if (updatedReview != null) {
                    val index = state.value.studyIndex
                    if (index < updatedReview.words.size) {
                        showNextCard(updatedReview, index)
                    } else {
                        speech.stop()
                        completedReviewFlashcards = true
                        mutable.update { it.copy(session = updatedReview, awaitingResult = true) }
                        finishSession(updatedReview)
                    }
                }
            } catch (e: Exception) {
                fail(e)
                mutable.update { it.copy(studyVocabularyRevision = it.studyVocabularyRevision + 1) }
                savedWords.refreshMembership()
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun rate(choice: RatingChoice) {
        val uiState = state.value
        val session = uiState.session ?: return
        val word = session.words.getOrNull(uiState.studyIndex) ?: return
        if (!uiState.revealedOnce || uiState.busy || uiState.conflict || uiState.awaitingResult ||
            uiState.confirm == ConfirmAction.REMOVE_STUDY_WORD || (ratingCommand != null && ratingCommand?.choice != choice)
        ) return
        if (isRecommendedSession(session.id)) {
            recommendedRatings[word.id] = choice
            mutable.update { it.copy(ratingFeedbackVersion = it.ratingFeedbackVersion + 1) }
            val nextIndex = uiState.studyIndex + 1
            if (nextIndex >= session.words.size) finishRecommendedSession(session) else showNextCard(session, nextIndex)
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
                if (choice == RatingChoice.NOT_REMEMBERED && !session.srs) {
                    // The store saves words the learner did not remember.
                    savedWords.markSaved(word.id)
                    savedWords.syncSoon()
                }
                mutable.update { it.copy(pendingRating = null, ratingFeedbackVersion = it.ratingFeedbackVersion + 1) }
                if (session.source.isTopic && !reviewTopicOnly) {
                    val nextIndex = uiState.studyIndex + 1
                    val active = checkNotNull(state.value.session)
                    showNextCard(active, nextIndex)
                    topicRefill?.afterRating(active, nextIndex)
                } else if (receipt.completed) {
                    completedReviewFlashcards = session.srs
                    mutable.update { it.copy(awaitingResult = true) }
                    finishSession(session)
                } else {
                    val nextIndex = if (reviewTopicOnly) uiState.studyIndex + 1 else receipt.nextWordId
                        ?.let { id -> session.words.indexOfFirst { it.id == id } }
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
                if (e.isConflict() && !ratingAccepted) {
                    ratingCommand = null
                    mutable.update {
                        it.copy(conflict = true, pendingRating = null, error = "Dữ liệu học đã thay đổi. Kết thúc buổi này rồi tải lại danh sách.")
                    }
                } else fail(e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun showNextCard(session: StudySession, index: Int) {
        speech.stop()
        mutable.update { it.copy(session = session, studyIndex = index, flipped = false, revealedOnce = false, pendingRating = null, notice = null) }
        rememberDisplayedCard(session, index)
        autoReadCurrent()
    }

    fun retryTopicWords() {
        val current = state.value
        val session = current.session ?: return
        if (current.phase != StudyPhase.STUDYING || current.busy || current.awaitingResult) return
        topicRefill?.retry(session, current.studyIndex)
    }

    private fun applyTopicRefill(sessionId: String, update: TopicSessionRefill.Update) {
        val current = state.value
        val session = current.session ?: return
        if (current.phase != StudyPhase.STUDYING || session.id != sessionId || current.awaitingResult) return
        when (update) {
            TopicSessionRefill.Update.Loading -> mutable.update { it.copy(loadingTopicWords = true, topicWordsError = null) }
            is TopicSessionRefill.Update.Extended -> {
                val added = update.session.words.size - session.words.size
                val wasWaiting = current.studyIndex >= session.words.size
                mutable.update { it.copy(session = update.session, notice = "Đã thêm $added từ vào chủ đề") }
                if (wasWaiting) autoReadCurrent()
            }
            is TopicSessionRefill.Update.Failed -> mutable.update { it.copy(topicWordsError = update.error.userMessage()) }
            TopicSessionRefill.Update.Finished -> mutable.update { it.copy(loadingTopicWords = false) }
        }
    }

    private fun closeTopicRefill() {
        topicRefill?.close()
        topicRefill = null
    }

    fun retryRating() {
        state.value.pendingRating?.let { rate(it.choice) }
    }

    fun resolveConflict() {
        if (state.value.conflict) endSession()
    }

    fun askEnd() = mutable.update { it.copy(confirm = ConfirmAction.END_SESSION) }
    fun askEndPractice() = mutable.update { it.copy(confirm = ConfirmAction.END_REVIEW_PRACTICE) }

    fun dismissConfirm() {
        removalTarget = null
        mutable.update { it.copy(confirm = null, studyRemovalName = null) }
    }

    fun confirm() {
        val current = state.value
        val action = current.confirm ?: return
        val target = removalTarget
        dismissConfirm()
        when (action) {
            ConfirmAction.REMOVE_STUDY_WORD -> {
                val session = current.session
                if (target != null && session != null && current.canChangeStudyWord(session.id, target.wordId)) removeStudyWord(target, session)
            }
            ConfirmAction.END_SESSION -> endSession()
            ConfirmAction.END_REVIEW_PRACTICE -> finishReviewPractice()
            else -> Unit
        }
    }

    fun endSession() {
        val session = state.value.session ?: return
        if (state.value.busy) return
        speech.stop()
        closeTopicRefill()
        mutable.update { it.copy(busy = true, awaitingResult = true, loadingTopicWords = false, error = null) }
        viewModelScope.launch {
            try {
                finishSession(session)
            } catch (e: Exception) {
                fail(e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun finishSession(session: StudySession) {
        closeTopicRefill()
        if (isRecommendedSession(session.id)) {
            finishRecommendedSession(session)
            return
        }
        val command = endCommandId ?: UUID.randomUUID().toString().also { endCommandId = it }
        val result = sessionStore(session.id).end(session.id, command)
        if (completedReviewFlashcards && result.rated == session.words.size && session.words.isNotEmpty()) {
            speech.stop()
            val british = state.value.britishAccent
            val hasVoice = speech.configuration(british, false) != null || speech.configuration(!british, false) != null
            reviewPractice = ReviewPractice(session.words, canListen = hasVoice)
        }
        var feedbackDelta = 0
        if (session.srs && reviewPractice == null && result.rated > 0) {
            recordSrsOutcome(session, result, practiceMissedIds = emptyList())
            feedbackDelta = 1
        }
        mutable.update {
            it.copy(
                phase = if (reviewPractice != null) StudyPhase.PRACTICE else StudyPhase.RESULT,
                result = result,
                pendingRating = null,
                awaitingResult = false,
                loadingTopicWords = false,
                audioError = null,
                adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta,
            )
        }
    }

    internal fun advanceReviewPractice() {
        val practice = reviewPractice ?: return
        if (state.value.phase != StudyPhase.PRACTICE || !practice.roundComplete) return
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
            it.copy(phase = StudyPhase.RESULT, audioError = null, adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta)
        }
    }

    fun flushTopicStudy() {
        val sync = topicStudySync ?: return
        viewModelScope.launch {
            try {
                sync.flush()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Pending batches stay in the outbox until the connection returns.
            }
        }
    }

    fun clearMessages() = mutable.update { it.copy(error = null, notice = null, audioError = null) }
    fun dismissAuth() = mutable.update { it.copy(authRequired = false) }

    private fun fail(e: Exception) {
        val message = e.userMessage()
        mutable.update { it.copy(error = message, authRequired = it.authRequired || e.isAuthRequired()) }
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
            adaptiveFeedback?.record(
                owner,
                SessionOutcomeRecord(
                    sessionId = session.id,
                    sourceType = AdaptiveSessionSourceType.RECOMMENDED,
                    modelVersion = recommendedMeta?.releaseId?.ifBlank { "sample-v1" } ?: "sample-v1",
                    topicId = recommendedMeta?.topicId,
                    level = recommendedMeta?.effectiveLevel ?: recommendedMeta?.level,
                    deliveredWordIds = session.words.map(Word::id),
                    deliveredMeaningIds = session.words.mapNotNull { it.meanings.firstOrNull()?.id },
                    rememberedWordIds = rememberedIds,
                    forgottenWordIds = forgotten,
                    completedAtMillis = now,
                ),
            )
            enqueueRemoteTopicStudy(recommendedMeta, session.words, priorSnapshot?.rememberedMeaningIds.orEmpty(), now)
            feedbackDelta = 1
        }
        mutable.update {
            it.copy(
                phase = StudyPhase.RESULT,
                result = result,
                pendingRating = null,
                awaitingResult = false,
                audioError = null,
                adaptiveFeedbackVersion = it.adaptiveFeedbackVersion + feedbackDelta,
            )
        }
    }

    private fun recordSrsOutcome(session: StudySession, result: StudyResult, practiceMissedIds: List<String>) {
        val feedback = adaptiveFeedback ?: return
        val forgottenSet = result.forgottenWordIds.toSet()
        val deliveredIds = session.words.map(Word::id)
        feedback.record(
            owner,
            SessionOutcomeRecord(
                sessionId = session.id,
                sourceType = AdaptiveSessionSourceType.SRS_REVIEW,
                modelVersion = "srs",
                deliveredWordIds = deliveredIds,
                deliveredMeaningIds = session.words.mapNotNull { it.meanings.firstOrNull()?.id },
                rememberedWordIds = deliveredIds.filterNot { it in forgottenSet },
                forgottenWordIds = result.forgottenWordIds,
                practiceMissedWordIds = practiceMissedIds,
                completedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    /** Queues the topic progress of a recommended session for the backend; sample sessions stay on the device. */
    private fun enqueueRemoteTopicStudy(recommended: RecommendedSession?, words: List<Word>, learnedMeaningIds: Set<String>, nowMillis: Long) {
        val outbox = topicStudyOutbox ?: return
        if (recommended == null) return
        if (recommended.releaseId.isBlank() || recommended.releaseId == SAMPLE_RELEASE_ID) return

        val occurredAtIso = Instant.ofEpochMilli(nowMillis).toString()
        val topicByMeaning = recommended.items.associate { it.meaningId to (it.topicId ?: recommended.topicId) }
        val attemptsByTopic = words.mapNotNull { word ->
            val choice = recommendedRatings[word.id] ?: return@mapNotNull null
            val meaningId = word.meanings.firstOrNull()?.id ?: return@mapNotNull null
            val topicId = topicByMeaning[meaningId] ?: return@mapNotNull null
            val outcome = when {
                meaningId in learnedMeaningIds && choice == RatingChoice.REMEMBERED -> TopicStudyOutcome.REMEMBERED
                meaningId in learnedMeaningIds -> TopicStudyOutcome.NOT_REMEMBERED
                choice == RatingChoice.REMEMBERED -> TopicStudyOutcome.LEARNED
                else -> return@mapNotNull null
            }
            topicId to TopicStudyAttempt(meaningId = meaningId, outcome = outcome, occurredAtIso = occurredAtIso)
        }.groupBy({ it.first }, { it.second })
        if (attemptsByTopic.isEmpty()) return
        viewModelScope.launch {
            // The answers are the learner's progress: finish writing them even if the screen goes away.
            withContext(NonCancellable) {
                attemptsByTopic.forEach { (topicId, attempts) ->
                    outbox.enqueue(
                        owner,
                        PendingTopicStudyBatch(
                            commandId = UUID.randomUUID().toString(),
                            releaseId = recommended.releaseId,
                            topicId = topicId,
                            attempts = attempts,
                            createdAtMillis = nowMillis,
                        ),
                    )
                }
            }
            flushTopicStudy()
        }
    }

    override fun onCleared() {
        closeTopicRefill()
        speech.stop()
        super.onCleared()
    }

    private companion object {
        const val RECOMMENDED_SESSION_PREFIX = "recommended-session:"
    }
}

internal class StudySessionViewModelFactory(
    private val savedWords: SavedWords,
    private val speech: SpeechPlayer,
    private val owner: String,
    private val adaptiveFeedback: AdaptiveFeedbackStore?,
    private val topicStudyOutbox: TopicStudyOutbox?,
    private val topicStudySync: TopicStudyUploader?,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        StudySessionViewModel(savedWords, speech, owner, adaptiveFeedback, topicStudyOutbox, topicStudySync) as T
}
