package com.fallen.data.game

import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalVocabularyWord

/** Plays Survival turns and keeps one saved run per mode. Runs come back as the rules wrote them. */
internal interface SurvivalEngine {
    /** The most encounters passed in one Endless run. */
    val record: Int
    /** Applies [command] to the saved run of [mode]; "resume" only reads it and returns null when there is none. */
    suspend fun execute(
        command: String,
        prior: SurvivalRun? = null,
        input: Map<String, Any?> = emptyMap(),
        mode: SurvivalMode = prior?.mode ?: SurvivalMode.JOURNEY,
    ): Map<String, Any?>?
    /** The words met in the last Endless turn. */
    suspend fun vocabulary(runId: String): List<SurvivalVocabularyWord>
    suspend fun rewards(runId: String): SurvivalRewards?
    fun close()
}
