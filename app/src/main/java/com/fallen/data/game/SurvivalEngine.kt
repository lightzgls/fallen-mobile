package com.fallen.data.game

import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4Rewards
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4VocabularyWord

/** Plays Survival turns and keeps one saved run per mode. Runs come back as the rules wrote them. */
internal interface SurvivalEngine {
    /** The most encounters passed in one Endless run. */
    val record: Int
    /** Applies [command] to the saved run of [mode]; "resume" only reads it and returns null when there is none. */
    suspend fun execute(
        command: String,
        prior: V4Run? = null,
        input: Map<String, Any?> = emptyMap(),
        mode: V4Mode = prior?.mode ?: V4Mode.JOURNEY,
    ): Map<String, Any?>?
    /** The words met in the last Endless turn. */
    suspend fun vocabulary(runId: String): List<V4VocabularyWord>
    suspend fun rewards(runId: String): V4Rewards?
    fun close()
}
