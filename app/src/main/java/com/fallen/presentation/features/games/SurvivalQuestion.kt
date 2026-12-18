package com.fallen.presentation.features.games

/** The kinds of question a Survival round can ask. */
internal enum class SurvivalChallenge { BLANK, LISTEN, SPELLING, SYNONYM }

/** One question of a Survival round, as the backend sends it. */
internal data class SurvivalQuestion(
    val id: String,
    val direction: String,
    val prompt: String,
    val options: List<String>,
    val challenge: SurvivalChallenge? = null,
    val letters: List<String> = emptyList(),
    val audioText: String? = null,
    val clue: String? = null,
)
