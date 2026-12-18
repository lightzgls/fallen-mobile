package com.fallen.domain.model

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
