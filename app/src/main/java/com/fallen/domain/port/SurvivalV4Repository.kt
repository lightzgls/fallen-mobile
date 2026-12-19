package com.fallen.domain.port

import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4RestChoice
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4SavedMode
import com.fallen.domain.model.V4Rewards
import com.fallen.domain.model.V4VocabularyWord

/** Survival runs (Journey and Endless), one saved run per mode. Close it when the screen leaves. */
internal interface SurvivalV4Repository {
    /** The words met in the last turn of an Endless run. */
    suspend fun vocabulary(runId: String): List<V4VocabularyWord>
    suspend fun saved(mode: V4Mode): V4SavedMode
    /** What a won Journey earned. */
    suspend fun rewards(runId: String): V4Rewards?
    /** Starts a new run, replacing the saved one of the same mode. */
    suspend fun start(mode: V4Mode): V4Run
    suspend fun begin(run: V4Run): V4Run
    suspend fun upgrade(run: V4Run, id: String): V4Run
    suspend fun reroll(run: V4Run): V4Run
    suspend fun rest(run: V4Run, choice: V4RestChoice): V4Run
    suspend fun action(run: V4Run, action: V4Action, canListen: Boolean): V4Run
    suspend fun fallbackListening(run: V4Run, questionId: String): V4Run
    suspend fun answer(run: V4Run, questionId: String, choice: Any): V4Run
    fun close()
}
