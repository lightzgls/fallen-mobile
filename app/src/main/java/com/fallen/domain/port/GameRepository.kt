package com.fallen.domain.port

import com.fallen.domain.model.Deck
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameSession
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.model.Word

/** Match and listen games, played online or on the device for guests. */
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
