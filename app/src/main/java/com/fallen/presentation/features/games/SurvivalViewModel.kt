package com.fallen.presentation.features.games

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.uncertainCallableWrites
import com.fallen.domain.model.Deck
import java.util.UUID
import kotlinx.coroutines.launch

internal class SurvivalViewModel(private val store: SurvivalStore) : ViewModel() {
    var decks by mutableStateOf<List<Deck>>(emptyList())
        private set
    var deck by mutableStateOf<Deck?>(null)
        private set
    var eligibility by mutableStateOf<SurvivalEligibility?>(null)
        private set
    var stage by mutableIntStateOf(1)
        private set
    var game by mutableStateOf<SurvivalSession?>(null)
        private set
    var pausedGame by mutableStateOf<SurvivalSession?>(null)
        private set
    var answerState by mutableStateOf<SurvivalAnswerState>(SurvivalAnswerState.Ready)
        private set
    val turn: SurvivalTurn? get() = (answerState as? SurvivalAnswerState.Playing)?.turn
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var retry by mutableStateOf<(() -> Unit)?>(null)
        private set
    var pendingWrite by mutableStateOf(false)
        private set
    private var introducedEncounter by mutableStateOf<Pair<String, Int>?>(null)
    private var visibleQuestion: Pair<String, String>? = null
    private var questionShownAt = 0L

    val ready: Boolean get() = eligibility?.let { it.count >= it.required } == true
    val canAnswer: Boolean get() = game?.status == SurvivalStatus.ACTIVE &&
        answerState == SurvivalAnswerState.Ready && !busy && !pendingWrite && retry == null &&
        game?.let(::hasIntroduced) == true

    init {
        read {
            if (game == null) game = store.recoverPending()
            if (game == null) pausedGame = store.latest()
            game?.let { finishIntro(it.id, it.round) }
            loadSources()
        }
    }

    private suspend fun loadSources() {
        decks = store.decks()
        eligibility = store.eligibility(deck)
    }

    fun selectSource(selected: Deck?) {
        if (busy || pendingWrite || selected?.id == deck?.id) return
        deck = selected
        stage = 1
        eligibility = null
        read { eligibility = store.eligibility(selected) }
    }

    fun selectStage(selected: Int) {
        val journey = eligibility?.journey ?: return
        if (!busy && !pendingWrite && selected in 1..minOf(journey.unlocked, journey.stages)) stage = selected
    }

    fun start(listening: Boolean, skill: SurvivalSkill, relaxed: Boolean) {
        if (!ready || busy || pendingWrite || game != null) return
        val selected = deck
        val stage = stage.takeIf { eligibility?.journey != null }
        val challengeMode = if (listening) "MIXED_WITH_AUDIO" else "MIXED"
        write { id ->
            game = store.start(id, selected, challengeMode, skill, stage, relaxed)
            pausedGame = null
        }
    }

    fun answer(choice: Int? = null, spelled: String? = null, action: SurvivalCommand = SurvivalCommand.ATTACK) {
        val current = game ?: return
        val question = current.question ?: return
        if (!canAnswer) return
        val responseMs = if (visibleQuestion == (current.id to question.id)) {
            (SystemClock.elapsedRealtime() - questionShownAt).takeIf { it in 0L..86_400_000L }
        } else null
        visibleQuestion = null
        write(current.id) { id ->
            answerState = SurvivalAnswerState.Submitting(choice, id)
            try {
                val result = store.answer(id, current, question, choice, spelled, action, responseMs)
                answerState = SurvivalAnswerState.Playing(SurvivalTurn(current, result.game, result.feedback))
                game = result.game
            } catch (failure: LearningException) {
                if (failure.code !in uncertainCallableWrites) clearTurn()
                throw failure
            }
        }
    }

    fun advance(completed: SurvivalTurn) {
        if (turn === completed && completed.isComplete) clearTurn()
    }

    fun hasIntroduced(encounter: SurvivalSession): Boolean = encounter.reviewSize > 0 ||
        introducedEncounter == (encounter.id to encounter.round)

    fun questionVisible(sessionId: String, questionId: String) {
        val current = game ?: return
        val question = sessionId to questionId
        if (canAnswer && current.id == sessionId && current.question?.id == questionId && visibleQuestion != question) {
            visibleQuestion = question
            questionShownAt = SystemClock.elapsedRealtime()
        }
    }

    fun finishIntro(sessionId: String, round: Int) {
        val current = game ?: return
        if (turn == null && current.status == SurvivalStatus.ACTIVE && current.id == sessionId && current.round == round) {
            introducedEncounter = sessionId to round
        }
    }

    private fun clearTurn() {
        answerState = SurvivalAnswerState.Ready
    }

    fun pause() {
        if (busy || pendingWrite) return
        pausedGame = game
        game = null
        clearTurn()
    }

    fun resume() {
        val previous = pausedGame ?: return
        read {
            val resumed = store.get(previous.id)
            game = resumed
            finishIntro(resumed.id, resumed.round)
            pausedGame = null
        }
    }

    fun stop() {
        val current = game ?: return
        if (busy || pendingWrite || current.status != SurvivalStatus.ACTIVE) return
        write(current.id) { id ->
            game = store.stop(id, current)
            clearTurn()
        }
    }

    fun continueGame(review: Boolean, skill: SurvivalSkill? = null, replay: SurvivalReplay? = null) {
        val current = game ?: return
        if (busy || pendingWrite || current.status == SurvivalStatus.ACTIVE) return
        write(current.id) { id ->
            game = store.continueGame(id, current, review, skill, replay)
            clearTurn()
        }
    }

    fun useLeaf() {
        val current = game ?: return
        val kit = current.kit ?: return
        if (busy || pendingWrite || turn != null || current.status != SurvivalStatus.ACTIVE) return
        if (current.reviewSize > 0 || kit.leafUsed || kit.leaves < 1 || current.health >= current.maxHealth) return
        write(current.id) { id -> game = store.useLeaf(id, current) }
    }

    fun reset() {
        if (busy || pendingWrite) return
        game = null
        introducedEncounter = null
        pausedGame = null
        stage = 1
        clearTurn()
        error = null
        retry = null
        eligibility = null
        read { loadSources() }
    }

    private fun read(action: suspend () -> Unit): Unit =
        run(action, { retry = { read(action) } })

    private fun write(sessionId: String? = null, action: suspend (String) -> Unit) {
        val id = UUID.randomUUID().toString()
        submit(id, sessionId, action)
    }

    private fun submit(id: String, sessionId: String?, action: suspend (String) -> Unit) {
        run({
            pendingWrite = true
            action(id)
            pendingWrite = false
        }, { code ->
            pendingWrite = code in uncertainCallableWrites
            when {
                pendingWrite -> retry = { submit(id, sessionId, action) }
                code in setOf("CONFLICT", "LEAF_UNAVAILABLE") && sessionId != null -> retry = {
                    read {
                        game = store.get(sessionId)
                        clearTurn()
                    }
                }
                code == "INSUFFICIENT_GAME_SOURCE" -> {
                    eligibility = null
                    retry = { read { eligibility = store.eligibility(deck) } }
                }
            }
        })
    }

    private fun run(action: suspend () -> Unit, failed: (String) -> Unit) {
        if (busy) return
        busy = true
        error = null
        retry = null
        viewModelScope.launch {
            try {
                action()
            } catch (failure: LearningException) {
                error = when (failure.code) {
                    "INSUFFICIENT_GAME_SOURCE", "EMPTY_SOURCE" -> "Nguồn này chưa đủ từ để chơi Sinh tồn."
                    "CONFLICT" -> "Phiên đã thay đổi. Hãy tải lại để tiếp tục."
                    "PAYLOAD_LIMIT" -> "Nguồn từ quá lớn. Hãy chọn một bộ từ nhỏ hơn."
                    "SOURCE_EXHAUSTED" -> "Bạn đã gặp hết các từ trong nguồn này."
                    "LEAF_UNAVAILABLE" -> "Chưa thể dùng Lá hồi sức. Hãy tải lại trận đấu."
                    "LOCAL_WRITE_FAILED" -> "Chưa lưu được lượt trên thiết bị. Hãy thử lại."
                    else -> "Chưa kết nối được. Hãy thử lại."
                }
                failed(failure.code)
            } finally {
                busy = false
            }
        }
    }
}
