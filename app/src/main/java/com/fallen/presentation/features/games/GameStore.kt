package com.fallen.presentation.features.games

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.asMap
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.port.SpeechConfiguration
import kotlinx.coroutines.delay

internal enum class GameMode(val title: String) {
    MATCH_MEANINGS("Nối nghĩa"),
    LISTEN_AND_TYPE("Nghe điền từ"),
}

internal data class GameQuestion(
    val id: String,
    val spelling: String,
    val alternatives: List<String>,
    val meaningId: String,
    val meaning: String,
    val firstResult: String?,
    val partOfSpeech: String,
    val wordId: String? = null,
    val examples: List<MeaningExample> = emptyList(),
)

internal fun Meaning.gameExamples(): List<MeaningExample> =
    examples.filter { it.text.isNotBlank() }.ifEmpty {
        if (example.isBlank()) emptyList() else listOf(MeaningExample(example, translation))
    }

internal data class GameRound(val id: String, val order: Int, val questions: List<GameQuestion>)
internal data class GameResult(val correct: Int, val incorrect: Int, val unanswered: Int, val bestStreak: Int, val accuracy: Int?, val practiced: Int)
internal data class GameSession(val id: String, val version: Int, val round: GameRound, val bestStreak: Int = 0)

internal interface GameRepository {
    suspend fun decks(): List<Deck>
    suspend fun preview(deck: Deck?): List<Word> = emptyList()
    suspend fun examples(question: GameQuestion): List<MeaningExample> = question.examples
    suspend fun eligible(mode: GameMode, deck: Deck?): Int
    suspend fun start(id: String, mode: GameMode, deck: Deck?, voice: SpeechConfiguration?): GameSession
    suspend fun next(id: String, game: GameSession, voice: SpeechConfiguration?): GameSession
    suspend fun save(id: String, game: GameSession, reason: String, first: List<Map<String, Any?>>, completion: List<Map<String, Any?>>): GameSession
    suspend fun end(id: String, game: GameSession, cancelRound: Boolean): GameResult
}

internal class GameStore(private val learning: FirebaseLearningStore) : GameRepository {
    private val callable = learning.callable
    private val receipts = CommandReceipts(callable)

    override suspend fun decks() = learning.gameDecks()

    override suspend fun preview(deck: Deck?) =
        learning.previewWords(StudySource(deck?.id, deck?.revisionId))

    override suspend fun examples(question: GameQuestion): List<MeaningExample> {
        val wordId = question.wordId ?: return emptyList()
        return learning.word(wordId).meanings
            .firstOrNull { it.id == question.meaningId }
            ?.gameExamples().orEmpty()
    }

    override suspend fun eligible(mode: GameMode, deck: Deck?): Int {
        val result = callable.call("getEligibleGameSource", mapOf("mode" to mode.name, "source" to source(deck)))
        return result.number("count")
    }

    override suspend fun start(id: String, mode: GameMode, deck: Deck?, voice: SpeechConfiguration?): GameSession {
        val result = submit("startGame", id, mapOf("mode" to mode.name, "source" to source(deck)) + tts(voice))
        val game = result["game"].asMap()
        return GameSession(game.string("id"), game.number("version"), round(result["firstRound"].asMap()))
    }

    override suspend fun next(id: String, game: GameSession, voice: SpeechConfiguration?): GameSession {
        val result = submit("createRound", id, request(game) + tts(voice))
        return game.copy(version = result.number("gameVersion"), round = round(result["round"].asMap()))
    }

    override suspend fun save(
        id: String,
        game: GameSession,
        reason: String,
        first: List<Map<String, Any?>>,
        completion: List<Map<String, Any?>>,
    ): GameSession {
        val result = submit("saveRound", id, request(game) + mapOf(
            "roundId" to game.round.id,
            "finishReason" to reason,
            "firstAnswers" to first,
            "completionAnswers" to completion,
        ))
        return game.copy(
            version = result.number("gameVersion"),
            round = round(result["round"].asMap()),
            bestStreak = result.number("bestStreak"),
        )
    }

    override suspend fun end(id: String, game: GameSession, cancelRound: Boolean): GameResult {
        val payload = request(game).toMutableMap()
        if (cancelRound) payload["cancelledRoundId"] = game.round.id
        val result = submit("endGame", id, payload)
        return GameResult(
            result.number("correctCount"), result.number("incorrectCount"), result.number("unansweredCount"),
            result.number("bestStreak"), (result["accuracy"] as? Number)?.toInt(),
            result.number("practicedWordCount"),
        )
    }

    private suspend fun submit(name: String, id: String, payload: Map<String, Any?>): Map<String, Any?> {
        repeat(8) {
            try {
                return receipts.submit(name, id, payload, "commandId")
            } catch (error: LearningException) {
                if (error.code != "COMMAND_PENDING") throw error
            }
            delay(750)
        }
        throw LearningException("COMMAND_PENDING")
    }

    private fun request(game: GameSession) = mapOf("sessionId" to game.id, "expectedGameVersion" to game.version)

    private fun source(deck: Deck?) = if (deck == null) {
        mapOf("sourceType" to "PERSONAL_VOCABULARY")
    } else {
        mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to deck.id, "revisionId" to deck.revisionId)
    }

    private fun tts(voice: SpeechConfiguration?): Map<String, Any?> = if (voice == null) emptyMap() else mapOf(
        "ttsConfig" to mapOf("locale" to voice.locale, "engineId" to voice.engineId, "voiceName" to voice.voiceName, "rate" to voice.rate),
    )

    private fun round(data: Map<String, Any?>): GameRound {
        val questions = data["questions"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return GameRound(data.string("id"), data.number("order"), questions.map { item ->
            val question = item.asMap()
            val word = question["wordCopy"].asMap()
            GameQuestion(
                question.string("id"), word.string("spelling"), (word["otherSpellings"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                word.string("meaningId"), word.string("meaning"), question["firstResult"] as? String,
                word["partOfSpeech"] as? String ?: "",
                wordId = word["wordId"] as? String,
            )
        })
    }

    private fun Map<String, Any?>.string(key: String) = this[key] as? String ?: throw LearningException("INVALID_RESPONSE")
    private fun Map<String, Any?>.number(key: String) = (this[key] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
}
