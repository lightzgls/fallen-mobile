package com.fallen.domain.model

internal enum class GameMode(val title: String, val minimumWords: Int) {
    MATCH_MEANINGS("Nối nghĩa", 5),
    LISTEN_AND_TYPE("Nghe điền từ", 1),
}

internal enum class GameSourceKind { SAVED, TOPIC, DECK }

/**
 * Where a game takes its words from. [words] counts the ones playable in that game; a topic always has
 * enough, so it names the [level] its words are chosen for instead.
 */
internal data class GameSource(
    val kind: GameSourceKind,
    val id: String,
    val name: String,
    val words: Int? = null,
    val level: String? = null,
    val image: String? = null,
    val revisionId: String? = null,
) {
    fun isReady(mode: GameMode) = words == null || words >= mode.minimumWords
}

internal data class GameQuestion(
    val id: String,
    val spelling: String,
    val meaningId: String,
    val meaning: String,
    val partOfSpeech: String,
    val examples: List<MeaningExample> = emptyList(),
)

internal fun Meaning.gameExamples(): List<MeaningExample> =
    examples.filter { it.text.isNotBlank() }.ifEmpty {
        if (example.isBlank()) emptyList() else listOf(MeaningExample(example, translation))
    }

/** The first answer to a question; one given after a hint does not count as known. */
internal data class GameAnswer(val questionId: String, val correct: Boolean, val hinted: Boolean = false)
internal data class GameRound(val id: String, val order: Int, val questions: List<GameQuestion>)
internal data class GameResult(val correct: Int, val incorrect: Int, val unanswered: Int, val bestStreak: Int, val accuracy: Int?, val practiced: Int)
internal data class GameSession(val id: String, val round: GameRound, val bestStreak: Int = 0)
