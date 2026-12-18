package com.fallen.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.fallen.app.di.LearningGraph
import com.fallen.data.game.OfflineEndless
import com.fallen.data.game.SurvivalV4Store
import com.fallen.data.game.SurvivalWriteJournal
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.survival.SurvivalV4Screen

/** Opens the Survival screen the way the app does, from a Firebase store and an owner. */
@Composable
internal fun SurvivalV4ForStore(
    learning: FirebaseLearningStore,
    speech: SpeechPlayer,
    owner: String,
    history: HistoryStore? = null,
    showEntry: Boolean = false,
    onAnimationMeasured: ((startNanos: Long, endNanos: Long) -> Unit)? = null,
    back: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val survival = remember(learning, owner) {
        val graph = LearningGraph.get(context)
        SurvivalV4Store(learning.callable, SurvivalWriteJournal(context, "v4:$owner"), OfflineEndless(context, owner, history, null, graph.dictionary, graph.topicContent))
    }
    DisposableEffect(survival) { onDispose { survival.close() } }
    SurvivalV4Screen(
        survival, speech, owner, remember(context) { LocalLearnerProfileStore(context) }, learning, history,
        onAnimationMeasured = onAnimationMeasured, showEntry = showEntry, back = back,
    )
}
