package com.fallen.data.game

import com.fallen.core.errors.LearningException
import com.fallen.data.learner.DeviceLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.data.learner.lookupKey
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameRound
import com.fallen.domain.model.GameSession
import com.fallen.domain.model.GameSource
import com.fallen.domain.model.GameSourceKind
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.gameExamples
import com.fallen.domain.port.ActivityLog
import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.LearnerProfileStore
import java.util.UUID

private const val MAX_LISTEN_LETTERS = 14
private val listenSpelling = Regex("[A-Za-z]+(?:['-][A-Za-z]+)*")

/** Games over one learner's saved words, the bundled topics and the decks already on the device. */
internal class LocalGameRepository(
    private val owner: String,
    private val learning: DeviceLearningStore,
    private val topics: TopicStore?,
    private val profiles: LearnerProfileStore,
    private val activity: ActivityLog,
) : GameRepository {
    private class Play(val mode: GameMode, val words: List<Word>) {
        val id = UUID.randomUUID().toString()
        var order = 0
        var saved = true
        var questions = emptyList<GameQuestion>()
        var correct = 0
        var incorrect = 0
        var unanswered = 0
        var streak = 0
        var best = 0
    }

    private var play: Play? = null

    override suspend fun sources(mode: GameMode): List<GameSource> {
        val saved = GameSource(GameSourceKind.SAVED, "saved", "Đã lưu", words = playable(mode, savedWords()).size)
        val profile = profiles.read(owner)
        val level = profile.level?.code ?: TopicLevel.A1.name
        val catalog = topics?.topics().orEmpty()
            .sortedBy { topic -> profile.selectedTopicIds.indexOf(topic.id).takeIf { it >= 0 } ?: Int.MAX_VALUE }
            .map { GameSource(GameSourceKind.TOPIC, it.id, it.title, level = level) }
        val decks = learning.downloadedDecks().map { deck ->
            GameSource(
                GameSourceKind.DECK, deck.id, deck.name, words = playable(mode, deckWords(deck.id, deck.revisionId)).size,
                image = deck.image, revisionId = deck.revisionId,
            )
        }
        return listOf(saved) + catalog + decks
    }

    override suspend fun preview(mode: GameMode, source: GameSource) = words(mode, source).take(2)

    override suspend fun start(mode: GameMode, source: GameSource): GameSession {
        val words = words(mode, source).shuffled()
        if (words.size < mode.minimumWords) throw LearningException("INSUFFICIENT_GAME_SOURCE")
        val started = Play(mode, if (mode == GameMode.MATCH_MEANINGS) withDistinctMeanings(words, mode.minimumWords) else words)
        deal(started)
        play = started
        return started.view()
    }

    override suspend fun next(game: GameSession): GameSession {
        val current = current(game)
        if (!current.saved) throw LearningException("CONFLICT")
        deal(current)
        return current.view()
    }

    override suspend fun save(game: GameSession, answers: List<GameAnswer>): GameSession {
        val current = current(game)
        if (current.saved) throw LearningException("CONFLICT")
        val counted = answers.distinctBy { it.questionId }.filter { answer -> current.questions.any { it.id == answer.questionId } }
        for (answer in counted) {
            if (answer.correct && !answer.hinted) {
                current.correct++
                current.streak++
            } else {
                current.incorrect++
                current.streak = 0
            }
            current.best = maxOf(current.best, current.streak)
        }
        current.unanswered += current.questions.size - counted.size
        current.saved = true
        activity.add(if (current.mode == GameMode.MATCH_MEANINGS) ActivityKind.MATCH else ActivityKind.LISTEN, counted.size)
        return current.view()
    }

    override suspend fun end(game: GameSession): GameResult {
        val current = current(game)
        if (!current.saved) current.unanswered += current.questions.size
        play = null
        val answered = current.correct + current.incorrect
        return GameResult(
            current.correct, current.incorrect, current.unanswered, current.best,
            accuracy = if (answered == 0) null else current.correct * 100 / answered, practiced = answered,
        )
    }

    private fun current(game: GameSession) = play?.takeIf { it.id == game.id } ?: throw LearningException("NOT_FOUND")

    private fun deal(play: Play) {
        val size = play.mode.minimumWords
        val words = play.words.drop(play.order * size).take(size)
        if (words.size < size) throw LearningException("SOURCE_EXHAUSTED")
        play.order++
        play.saved = false
        play.questions = words.mapIndexed { index, word ->
            val meaning = word.meanings.first()
            GameQuestion("${play.order}-$index", word.spelling, meaning.id, meaning.text, meaning.partOfSpeech, meaning.gameExamples())
        }
    }

    private fun Play.view() = GameSession(id, GameRound("$id-$order", order, questions), best)

    private suspend fun words(mode: GameMode, source: GameSource): List<Word> = playable(
        mode,
        when (source.kind) {
            GameSourceKind.SAVED -> savedWords()
            GameSourceKind.DECK -> deckWords(source.id, source.revisionId)
            GameSourceKind.TOPIC -> topics?.playWords(source.id, source.level, studied = 10, fresh = 40) { fits(mode, it) }.orEmpty()
        },
    )

    private suspend fun savedWords() = learning.source(StudySource()).words

    private suspend fun deckWords(id: String, revision: String?) = learning.source(StudySource(id, revision)).words

    private fun playable(mode: GameMode, words: List<Word>) = words.filter { fits(mode, it) }
        .distinctBy { lookupKey(it.spelling) }
        .let { fitting -> if (mode == GameMode.MATCH_MEANINGS) fitting.distinctBy { lookupKey(it.meanings.first().text) } else fitting }

    /** A listening word is a single English word: the voice spells out abbreviations, and a phrase does not fit the letter slots. */
    private fun fits(mode: GameMode, word: Word): Boolean {
        if (word.spelling.isBlank() || word.meanings.firstOrNull()?.text.isNullOrBlank()) return false
        return mode == GameMode.MATCH_MEANINGS ||
            word.spelling.length in 2..MAX_LISTEN_LETTERS && listenSpelling.matches(word.spelling) && word.spelling.any(Char::isLowerCase)
    }
}

/**
 * Orders [words] so that each round of [roundSize] has no two words sharing a meaning, such as "nhà"
 * and "nhà; mái ấm": the learner could not tell which pair is wanted. Falls back to any word when the source is too small.
 */
internal fun withDistinctMeanings(words: List<Word>, roundSize: Int): List<Word> {
    fun parts(word: Word) = word.meanings.first().text.split(',', ';', '/').map(::lookupKey).filter(String::isNotEmpty)
    val remaining = words.toMutableList()
    val ordered = mutableListOf<Word>()
    while (remaining.isNotEmpty()) {
        val used = mutableSetOf<String>()
        repeat(minOf(roundSize, remaining.size)) {
            val next = remaining.firstOrNull { word -> parts(word).none { it in used } } ?: remaining.first()
            remaining -= next
            used += parts(next)
            ordered += next
        }
    }
    return ordered
}
