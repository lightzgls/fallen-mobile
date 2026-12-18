package com.fallen.domain.port

import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4RestChoice
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4SavedMode
import com.fallen.domain.model.V4Summary
import com.fallen.domain.model.V4VocabularyWord

/**
 * Survival runs (Journey and Endless). Online runs go through the backend; Endless can also run on
 * the device when the offline engine ships with the build. Close it when the screen leaves.
 */
internal interface SurvivalV4Repository {
    /** True when new runs and saved-run reads go to the device instead of the backend. */
    var localMode: Boolean
    /** Whether the offline Endless engine is in this build. */
    val offlineAvailable: Boolean
    suspend fun vocabulary(runId: String): List<V4VocabularyWord>
    suspend fun prepareVocabulary(runId: String, interests: List<String>, level: String, recentQueries: List<String>)
    suspend fun latest(mode: V4Mode = V4Mode.JOURNEY): V4Run?
    suspend fun latestMode(mode: V4Mode): V4SavedMode
    suspend fun summary(runId: String): V4Summary
    /** Replays a write that may not have reached the server, then reads the saved run. */
    suspend fun recover(mode: V4Mode): V4SavedMode
    suspend fun start(mode: V4Mode = V4Mode.JOURNEY): V4Run
    suspend fun restart(run: V4Run): V4Run
    suspend fun begin(run: V4Run): V4Run
    suspend fun upgrade(run: V4Run, id: String): V4Run
    suspend fun reroll(run: V4Run): V4Run
    suspend fun rest(run: V4Run, choice: V4RestChoice): V4Run
    suspend fun action(run: V4Run, action: V4Action, canListen: Boolean, lookedUpWordIds: List<String>): V4Run
    suspend fun fallbackListening(run: V4Run, questionId: String): V4Run
    suspend fun answer(run: V4Run, questionId: String, choice: Any, responseMs: Int?): V4Run
    fun close()
}
