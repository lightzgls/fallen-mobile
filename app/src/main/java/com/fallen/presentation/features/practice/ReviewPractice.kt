package com.fallen.presentation.features.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fallen.domain.model.Word
import kotlin.random.Random
import com.fallen.domain.model.GameMode

internal class ReviewPractice(
    reviewedWords: List<Word>,
    canListen: Boolean,
    private val random: Random = Random.Default,
) {
    val mode: GameMode
    private val rounds: List<List<Word>>
    private val answers = mutableMapOf<String, Boolean>()
    private var index by mutableIntStateOf(0)
    private var meaningOrder: List<Word> = emptyList()
    var selectedId by mutableStateOf<String?>(null)
        private set
    var wrongMeaningId by mutableStateOf<String?>(null)
        private set
    var matched by mutableStateOf(emptySet<String>())
        private set
    var listeningAnswer by mutableStateOf<Boolean?>(null)
        private set
    private var skipped by mutableStateOf(false)
    val words get() = rounds[index]
    val meanings get() = meaningOrder
    val count = reviewedWords.size
    val roundNumber get() = index + 1
    val roundCount get() = rounds.size
    val lastRound get() = roundNumber == roundCount
    val roundComplete get() = when (mode) {
        GameMode.MATCH_MEANINGS -> matched.size == words.size
        GameMode.LISTEN_AND_TYPE -> listeningAnswer != null || skipped
    }

    init {
        val shuffled = reviewedWords.shuffled(random)
        val matchRounds = if (shuffled.size >= 2 && shuffled.all { meaning(it).isNotBlank() }) matchRounds(shuffled) else emptyList()
        val canMatch = matchRounds.any { it.size >= 2 }
        mode = if (canMatch && (!canListen || random.nextBoolean())) GameMode.MATCH_MEANINGS else GameMode.LISTEN_AND_TYPE
        rounds = if (mode == GameMode.MATCH_MEANINGS) matchRounds else shuffled.map(::listOf)
        meaningOrder = rounds.first().shuffled(random)
    }

    fun selectWord(id: String) {
        if (id in matched) return
        selectedId = id
        wrongMeaningId = null
    }

    fun selectMeaning(id: String) {
        val selected = selectedId ?: return
        if (id in matched) return
        val correct = id == selected
        answers.putIfAbsent(selected, correct)
        if (correct) {
            matched = matched + selected
            selectedId = null
        }
        wrongMeaningId = id.takeUnless { correct }
    }

    fun checkListening(answer: String) {
        if (roundComplete || answer.isBlank()) return
        val word = words.single()
        val correct = normalizeGameAnswer(answer) == normalizeGameAnswer(word.spelling)
        answers[word.id] = correct
        listeningAnswer = correct
    }

    fun skipListening() {
        if (!roundComplete) skipped = true
    }

    fun advance() {
        if (!roundComplete || lastRound) return
        meaningOrder = rounds[index + 1].shuffled(random)
        selectedId = null
        wrongMeaningId = null
        matched = emptySet()
        listeningAnswer = null
        skipped = false
        index++
    }

    fun result(): ReviewPracticeResult = ReviewPracticeResult(
        mode, answers.values.count { it }, answers.size, count,
        rounds.flatten().filter { answers[it.id] != true }.map { it.id },
    )

    // Keep indistinguishable labels in different rounds, while retaining every reviewed word.
    private fun matchRounds(words: List<Word>): List<List<Word>> {
        val groups = MutableList((words.size + 4) / 5) { mutableListOf<Word>() }
        for (word in words) {
            val spelling = normalizeGameAnswer(word.spelling)
            val meaning = normalizeGameAnswer(meaning(word))
            val group = groups.filter { candidates ->
                candidates.size < 5 && candidates.none {
                    normalizeGameAnswer(it.spelling) == spelling || normalizeGameAnswer(meaning(it)) == meaning
                }
            }.minByOrNull { it.size }
            if (group != null) group.add(word) else groups.add(mutableListOf(word))
        }
        return groups.filter { it.isNotEmpty() }
    }

    companion object {
        fun meaning(word: Word): String =
            (word.meanings + word.englishMeanings).firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
    }
}

internal data class ReviewPracticeResult(
    val mode: GameMode,
    val correct: Int,
    val answered: Int,
    val total: Int,
    val needsPractice: List<String>,
)
