package com.fallen.domain.port

import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameSession
import com.fallen.domain.model.GameSource
import com.fallen.domain.model.Word

/** Match and listen games, dealt and scored on the device. */
internal interface GameRepository {
    /** Saved words first, then topics, then the downloaded decks. */
    suspend fun sources(mode: GameMode): List<GameSource>
    /** A few words from [source], for the picture on the setup page. */
    suspend fun preview(mode: GameMode, source: GameSource): List<Word>
    suspend fun start(mode: GameMode, source: GameSource): GameSession
    suspend fun next(game: GameSession): GameSession
    /** Scores the open round from the first [answers], in the order given. */
    suspend fun save(game: GameSession, answers: List<GameAnswer>): GameSession
    /** Closes the game; questions of a round that was not saved count as unanswered. */
    suspend fun end(game: GameSession): GameResult
}
