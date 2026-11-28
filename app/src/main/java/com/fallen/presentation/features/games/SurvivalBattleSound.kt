package com.fallen.presentation.features.games

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import java.util.concurrent.ConcurrentHashMap

@Composable
internal fun SurvivalBattleSound(turn: SurvivalTurn?, phase: SurvivalPhase) {
    val preferences = LocalStudyPreferences.current
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptic = LocalHapticFeedback.current
    val bank = remember(context, preferences.survivalSounds) {
        if (preferences.survivalSounds) SurvivalSoundBank(context) else null
    }
    DisposableEffect(bank) { onDispose { bank?.release() } }
    val contacted = phase >= SurvivalPhase.IMPACT
    val complete = phase == SurvivalPhase.COMPLETE
    val striking = phase == SurvivalPhase.STRIKE
    LaunchedEffect(turn, striking, contacted, complete) {
        if (turn == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        val ended = turn.victorious || turn.playerDefeated
        if (striking && turn.takeCue(SurvivalPhase.STRIKE)) {
            bank?.play(R.raw.survival_cast)
        }
        if (contacted && turn.takeCue(SurvivalPhase.IMPACT)) {
            if (!ended || !complete) {
                bank?.play(if (turn.feedback.correct) R.raw.survival_strike else R.raw.survival_counter)
            }
            if (preferences.haptics && preferences.survivalHaptics) {
                haptic.performHapticFeedback(
                    if (turn.feedback.correct || turn.guarded) HapticFeedbackType.Confirm else HapticFeedbackType.Reject,
                )
            }
        }
        if (complete && ended && turn.takeCue(SurvivalPhase.COMPLETE)) {
            bank?.play(if (turn.victorious) R.raw.survival_victory else R.raw.survival_defeat)
        }
    }
}

private class SurvivalSoundBank(context: Context) {
    private val ready = ConcurrentHashMap.newKeySet<Int>()
    private val pool = SoundPool.Builder().setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
    private val samples: Map<Int, Int>

    init {
        pool.setOnLoadCompleteListener { _, sample, status -> if (status == 0) ready.add(sample) }
        samples = listOf(R.raw.survival_cast, R.raw.survival_strike, R.raw.survival_counter, R.raw.survival_victory, R.raw.survival_defeat)
            .associateWith { pool.load(context, it, 1) }
    }

    fun play(resource: Int) {
        val sample = samples.getValue(resource)
        if (sample in ready) pool.play(sample, .42f, .42f, 1, 0, 1f)
    }

    fun release() = pool.release()
}
