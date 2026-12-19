package com.fallen.testing

import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.GameResult
import com.fallen.domain.model.GameRound
import com.fallen.domain.model.GameSession
import com.fallen.domain.model.GameSource
import com.fallen.domain.model.GameSourceKind
import com.fallen.domain.model.Word
import com.fallen.domain.port.GameRepository

/** Deals the written [rounds], whatever the source. */
internal class TestGames(
    private val sources: List<GameSource> = listOf(GameSource(GameSourceKind.SAVED, "saved", "Đã lưu", words = 5)),
    private vararg val rounds: List<GameQuestion>,
) : GameRepository {
    var answers = emptyList<GameAnswer>()
        private set

    override suspend fun sources(mode: GameMode) = sources
    override suspend fun preview(mode: GameMode, source: GameSource) = emptyList<Word>()
    override suspend fun start(mode: GameMode, source: GameSource) = GameSession("game", GameRound("r1", 1, rounds.first()))
    override suspend fun next(game: GameSession): GameSession {
        val order = game.round.order + 1
        return game.copy(round = GameRound("r$order", order, rounds[order - 1]))
    }
    override suspend fun save(game: GameSession, answers: List<GameAnswer>): GameSession {
        this.answers = answers
        return game
    }
    override suspend fun end(game: GameSession) = GameResult(0, 0, 0, 0, null, 0)
}
