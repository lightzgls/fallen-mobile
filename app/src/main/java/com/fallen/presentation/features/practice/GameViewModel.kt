package com.fallen.presentation.features.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameSession
import com.fallen.domain.model.GameSource
import com.fallen.domain.model.Word
import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.SpeechConfiguration
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.launch

/** Setup, rounds and result of one practice game. */
internal class GameViewModel(private val store: GameRepository, val mode: GameMode = GameMode.MATCH_MEANINGS) : ViewModel() {
    var sources by mutableStateOf<List<GameSource>>(emptyList())
        private set
    var source by mutableStateOf<GameSource?>(null)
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
    var playback: SpeechConfiguration? = null
        private set
    private val firstAnswers = linkedMapOf<String, GameAnswer>()

    val ready: Boolean get() = source?.isReady(mode) == true

    init {
        loadSources()
    }

    /** Reads the sources again, since words may have been saved since; keeps the chosen one, or takes the first with enough words. */
    private fun loadSources() = perform {
        val chosen = source
        sources = store.sources(mode)
        source = sources.firstOrNull { it.kind == chosen?.kind && it.id == chosen.id }
            ?: sources.firstOrNull { it.isReady(mode) } ?: sources.firstOrNull()
    }

    fun selectSource(source: GameSource) {
        if (!busy) this.source = source
    }

    suspend fun preview(): List<Word> = source?.let { store.preview(mode, it) }.orEmpty()

    fun start(configuration: SpeechConfiguration?) {
        val source = source?.takeIf { it.isReady(mode) } ?: return
        if (busy) return
        if (mode == GameMode.LISTEN_AND_TYPE && configuration == null) {
            error = "Thiết bị chưa có giọng đọc phù hợp. Hãy cài giọng tiếng Anh hoặc chọn giọng khác."
            return
        }
        perform {
            playback = configuration
            openRound(store.start(mode, source))
        }
    }

    fun selectWord(question: GameQuestion) {
        if (!busy && question.id !in matched) {
            selected = question
            wrong = false
            wrongMeaningId = null
        }
    }

    fun selectMeaning(choice: GameQuestion) {
        val question = selected ?: return
        if (busy || choice.id in matched) return
        wrong = choice.meaningId != question.meaningId
        rememberFirst(question, correct = !wrong)
        wrongMeaningId = choice.id.takeIf { wrong }
        if (!wrong) {
            matched = matched + question.id
            selected = null
        }
    }

    fun type(value: String, maxLength: Int = 300) {
        if (busy) return
        answer = clampListenAnswer(value, maxLength)
        wrong = false
    }

    val canHint: Boolean
        get() {
            val question = game?.round?.questions?.singleOrNull() ?: return false
            return !roundSaved && !busy && hintLevel < minOf(3, question.spelling.length)
        }

    fun hint() {
        if (canHint) hintLevel++
    }

    fun checkAnswer() {
        val question = game?.round?.questions?.singleOrNull() ?: return
        if (answer.isBlank() || busy) return
        wrong = normalizeGameAnswer(question.spelling) != normalizeGameAnswer(answer)
        rememberFirst(question, correct = !wrong, hinted = hintLevel > 0)
        if (!wrong) save()
    }

    fun completeMatch() {
        if (matched.size == game?.round?.questions?.size) save()
    }

    fun skip() = save(skipped = true)

    fun next() {
        val session = game ?: return
        if (roundSaved) perform { openRound(store.next(session)) }
    }

    /** Ends the game. Pairs already matched in an open round still count; a word being typed does not. */
    fun end() {
        val session = game ?: return
        perform {
            if (!roundSaved && mode == GameMode.MATCH_MEANINGS) store.save(session, firstAnswers.values.toList())
            result = store.end(session)
        }
    }

    fun playAgain() {
        game = null
        result = null
        loadSources()
    }

    private fun rememberFirst(question: GameQuestion, correct: Boolean, hinted: Boolean = false) {
        firstAnswers.putIfAbsent(question.id, GameAnswer(question.id, correct, hinted))
    }

    private fun save(skipped: Boolean = false) {
        val session = game ?: return
        if (roundSaved) return
        perform {
            game = store.save(session, firstAnswers.values.toList())
            roundSkipped = skipped
            roundSaved = true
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

    private fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                action()
            } catch (failure: LearningException) {
                error = when (failure.code) {
                    "INSUFFICIENT_GAME_SOURCE", "EMPTY_SOURCE" -> "Nguồn này chưa đủ từ để chơi."
                    "SOURCE_EXHAUSTED" -> "Bạn đã chơi hết từ phù hợp. Hãy xem tổng kết."
                    else -> "Chưa đọc được từ trên máy. Hãy mở lại trò chơi."
                }
            } finally {
                busy = false
            }
        }
    }
}

internal fun normalizeGameAnswer(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .trim().replace(Regex("[\\s\\p{Z}]+"), " ").lowercase(Locale.ENGLISH)

internal fun listenAnswerMaxLength(question: GameQuestion): Int =
    question.spelling.length.coerceAtLeast(1)

internal fun clampListenAnswer(value: String, maxLength: Int = 300): String =
    value.take(maxLength.coerceIn(1, 300))
