package com.fallen.presentation.features.survival

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.fallen.core.errors.LearningException
import com.fallen.data.game.LocalSurvivalRepository
import com.fallen.data.game.SurvivalEngine
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalVocabularyWord
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.survival.SurvivalScreen

/** Opens the Survival screen on [engine]; each [owner] keeps its own saved UI state. */
@Composable
internal fun SurvivalForEngine(
    engine: SurvivalEngine,
    speech: SpeechPlayer,
    owner: String,
    showEntry: Boolean = false,
    onAnimationMeasured: ((startNanos: Long, endNanos: Long) -> Unit)? = null,
    back: () -> Unit,
) {
    val survival = remember(engine) { LocalSurvivalRepository(engine) { _, _ -> } }
    DisposableEffect(survival) { onDispose { survival.close() } }
    SurvivalScreen(
        survival, speech, owner, onSaveWord = {},
        onAnimationMeasured = onAnimationMeasured, showEntry = showEntry, back = back,
    )
}

/**
 * Answers each turn with a written run instead of playing the rules, so a test can put any moment on screen.
 * The script gets the command and its input; "getRun" reads `run` and `endlessRecord`, "getRewards" reads `rewards`.
 */
internal class ScriptedEngine(private val script: RunScript) : SurvivalEngine {
    override var record = 0
        private set

    override suspend fun execute(command: String, prior: SurvivalRun?, input: Map<String, Any?>, mode: SurvivalMode): Map<String, Any?>? {
        if (command == "resume") {
            val saved = script.call("getRun", mapOf("mode" to mode.name))
            record = (saved["endlessRecord"] as? Int) ?: record
            return saved["run"]?.asMap()
        }
        val run = prior?.let { mapOf("runId" to it.id, "expectedVersion" to it.version) }.orEmpty()
        return script.call(command, run + input + ("mode" to mode.name))
    }

    override suspend fun rewards(runId: String): SurvivalRewards? =
        script.call("getRewards", mapOf("runId" to runId))["rewards"]?.asMap()?.let { SurvivalRewards(it["firstBossDefeated"] == true) }

    override suspend fun vocabulary(runId: String): List<SurvivalVocabularyWord> = throw LearningException("NOT_FOUND")
    override fun close() = Unit
}

internal fun interface RunScript {
    suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?>
}
