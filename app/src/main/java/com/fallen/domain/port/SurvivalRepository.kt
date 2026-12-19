package com.fallen.domain.port

import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRestChoice
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalSavedMode
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.model.SurvivalVocabularyWord

/** Survival runs (Journey and Endless), one saved run per mode. Close it when the screen leaves. */
internal interface SurvivalRepository {
    /** The words met in the last turn of an Endless run. */
    suspend fun vocabulary(runId: String): List<SurvivalVocabularyWord>
    suspend fun saved(mode: SurvivalMode): SurvivalSavedMode
    /** What a won Journey earned. */
    suspend fun rewards(runId: String): SurvivalRewards?
    /** Starts a new run, replacing the saved one of the same mode. */
    suspend fun start(mode: SurvivalMode): SurvivalRun
    suspend fun begin(run: SurvivalRun): SurvivalRun
    suspend fun upgrade(run: SurvivalRun, id: String): SurvivalRun
    suspend fun reroll(run: SurvivalRun): SurvivalRun
    suspend fun rest(run: SurvivalRun, choice: SurvivalRestChoice): SurvivalRun
    suspend fun action(run: SurvivalRun, action: SurvivalAction, canListen: Boolean): SurvivalRun
    suspend fun fallbackListening(run: SurvivalRun, questionId: String): SurvivalRun
    suspend fun answer(run: SurvivalRun, questionId: String, choice: Any): SurvivalRun
    fun close()
}
