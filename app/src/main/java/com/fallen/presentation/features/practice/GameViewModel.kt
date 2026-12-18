package com.fallen.presentation.features.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Deck
import com.fallen.domain.port.SpeechConfiguration
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameSession
import com.fallen.domain.port.GameRepository

internal class GameViewModel(private val store: GameRepository, initialMode: GameMode = GameMode.MATCH_MEANINGS) : ViewModel() {
    var decks by mutableStateOf<List<Deck>>(emptyList())
        private set
    var mode by mutableStateOf(initialMode)
        private set
    var deck by mutableStateOf<Deck?>(null)
        private set
    var eligible by mutableStateOf<Int?>(null)
        private set
    var game by mutableStateOf<GameSession?>(null)
        private set
    var result by mutableStateOf<GameResult?>(null)
        private set
    var roundSaved by mutableStateOf(false)
        private set
    var roundSkipped by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var retry by mutableStateOf<(() -> Unit)?>(null)
        private set
    var waitingForWrite by mutableStateOf(false)
        private set
    var selected by mutableStateOf<GameQuestion?>(null)
        private set
    var matched by mutableStateOf<Set<String>>(emptySet())
        private set
    var meaningOrder by mutableStateOf<List<GameQuestion>>(emptyList())
        private set
    var answer by mutableStateOf("")
        private set
    var hintLevel by mutableIntStateOf(0)
        private set
    var wrong by mutableStateOf(false)
        private set
    var wrongMeaningId by mutableStateOf<String?>(null)
        private set
    private var voice: SpeechConfiguration? = null
    val playback: SpeechConfiguration? get() = voice
    private val firstAnswers = linkedMapOf<String, Map<String, Any?>>()

    val ready: Boolean
        get() = eligible?.let { it >= if (mode == GameMode.MATCH_MEANINGS) 5 else 1 } == true

    init {
        load()
    }

    private fun load() = launchRead({
        decks = store.decks()
        eligible = store.eligible(mode, deck)
    }, ::load)

    fun selectSource(mode: GameMode, deck: Deck?) {
        if (busy || retry != null) return
        this.mode = mode
        this.deck = deck
        eligible = null
        checkSource()
    }

    private fun checkSource() = launchRead({ eligible = store.eligible(mode, deck) }, ::checkSource)

    suspend fun preview() = store.preview(deck)

    fun start(configuration: SpeechConfiguration?) {
        if (!ready || busy || retry != null) return
        if (mode == GameMode.LISTEN_AND_TYPE && configuration == null) {
            error = "Thiết bị chưa có giọng đọc phù hợp. Hãy cài giọng tiếng Anh hoặc chọn giọng khác."
            return
        }
        val selectedMode = mode
        val selectedDeck = deck
        write { id ->
            val session = store.start(id, selectedMode, selectedDeck, configuration)
            voice = configuration
            openRound(session)
        }
    }

    fun selectWord(question: GameQuestion) {
        if (!busy && retry == null && question.id !in matched) {
            selected = question
            wrong = false
            wrongMeaningId = null
        }
    }

    fun selectMeaning(choice: GameQuestion) {
        val question = selected ?: return
        if (busy || retry != null || choice.id in matched) return
        val attempt = mapOf("questionId" to question.id, "selectedMeaningId" to choice.meaningId)
        rememberFirst(question, attempt, 0)
        wrong = choice.meaningId != question.meaningId
        wrongMeaningId = choice.id.takeIf { wrong }
        if (!wrong) {
            matched = matched + question.id
            selected = null
        }
    }

    fun type(value: String, maxLength: Int = 300) {
        if (busy || retry != null) return
        answer = clampListenAnswer(value, maxLength)
        wrong = false
    }

    val canHint: Boolean
        get() {
            val question = game?.round?.questions?.singleOrNull() ?: return false
            return !roundSaved && !busy && retry == null && hintLevel < minOf(3, question.spelling.length)
        }

    fun hint() {
        if (canHint) hintLevel++
    }

    fun checkAnswer() {
        val question = game?.round?.questions?.singleOrNull() ?: return
        if (answer.isBlank() || busy || retry != null) return
        val attempt = mapOf("questionId" to question.id, "typedAnswer" to answer)
        rememberFirst(question, attempt, hintLevel)
        wrong = (listOf(question.spelling) + question.alternatives).none { normalizeGameAnswer(it) == normalizeGameAnswer(answer) }
        if (!wrong) save("COMPLETED", listOf(attempt))
    }

    fun completeMatch() {
        val questions = game?.round?.questions ?: return
        if (matched.size != questions.size) return
        val attempts = questions.map { mapOf("questionId" to it.id, "selectedMeaningId" to it.meaningId) }
        save("COMPLETED", attempts)
    }

    suspend fun examples(question: GameQuestion) = try {
        store.examples(question)
    } catch (_: LearningException) {
        emptyList()
    }

    fun skip() = save("SKIPPED")

    fun next() {
        val session = game ?: return
        if (roundSaved) write { id -> openRound(store.next(id, session, voice)) }
    }

    fun end() {
        val session = game ?: return
        val needsMatchSave = !roundSaved && mode == GameMode.MATCH_MEANINGS
        if (needsMatchSave) {
            save("STOP_AND_SAVE", finishSession = true)
        } else {
            write { id -> result = store.end(id, session, !roundSaved) }
        }
    }

    fun playAgain() {
        game = null
        result = null
        error = null
        checkSource()
    }

    private fun rememberFirst(question: GameQuestion, attempt: Map<String, Any?>, hint: Int) {
        firstAnswers.putIfAbsent(question.id, mapOf("answer" to attempt, "firstOrder" to firstAnswers.size + 1, "hintLevel" to hint))
    }

    private fun save(reason: String, completion: List<Map<String, Any?>> = emptyList(), finishSession: Boolean = false) {
        val session = game ?: return
        if (roundSaved) return
        val first = firstAnswers.values.toList()
        val endId = UUID.randomUUID().toString()
        write { id ->
            val saved = store.save(id, session, reason, first, completion)
            game = saved
            roundSkipped = reason == "SKIPPED"
            roundSaved = true
            if (finishSession) result = store.end(endId, saved, false)
        }
    }

    private fun openRound(session: GameSession) {
        firstAnswers.clear()
        matched = emptySet()
        selected = null
        wrong = false
        wrongMeaningId = null
        answer = ""
        hintLevel = 0
        meaningOrder = session.round.questions.shuffled()
        roundSaved = false
        roundSkipped = false
        game = session
    }

    private fun write(action: suspend (String) -> Unit) {
        if (busy || retry != null) return
        val id = UUID.randomUUID().toString()
        launchWrite { action(id) }
    }

    private fun launchWrite(action: suspend () -> Unit): Unit = runAction({
        waitingForWrite = true
        action()
        waitingForWrite = false
    }) { failure ->
        waitingForWrite = failure.code in uncertain
        if (waitingForWrite) retry = { launchWrite(action) }
    }

    private fun launchRead(action: suspend () -> Unit, tryAgain: () -> Unit) = runAction(action) {
        retry = tryAgain
    }

    private fun runAction(action: suspend () -> Unit, failed: (LearningException) -> Unit) {
        if (busy) return
        busy = true
        error = null
        retry = null
        viewModelScope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: LearningException) {
                error = when (failure.code) {
                    "INSUFFICIENT_GAME_SOURCE", "EMPTY_SOURCE" -> "Nguồn này chưa đủ từ để chơi."
                    "SOURCE_EXHAUSTED" -> "Bạn đã chơi hết từ phù hợp. Hãy xem tổng kết."
                    "TTS_UNAVAILABLE" -> "Chưa có giọng đọc phù hợp."
                    "COMMAND_PENDING" -> "Máy chủ đang xử lý. Hãy kiểm tra lại."
                    "CONFLICT" -> "Phiên đã thay đổi. Hãy mở lại trò chơi."
                    else -> "Chưa thể kết nối hoặc hoàn tất thao tác."
                }
                failed(failure)
            } finally {
                busy = false
            }
        }
    }

    private companion object {
        val uncertain = setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN", "INVALID_RESPONSE", "COMMAND_PENDING")
    }
}

internal fun normalizeGameAnswer(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .trim().replace(Regex("[\\s\\p{Z}]+"), " ").lowercase(Locale.ENGLISH)

internal fun listenAnswerMaxLength(question: GameQuestion): Int =
    maxOf(question.spelling.length, question.alternatives.maxOfOrNull { it.length } ?: 0).coerceAtLeast(1)

internal fun clampListenAnswer(value: String, maxLength: Int = 300): String =
    value.take(maxLength.coerceIn(1, 300))
