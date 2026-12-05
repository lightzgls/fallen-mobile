package com.fallen.presentation.features.games

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.SurvivalMotion
import java.util.concurrent.ConcurrentHashMap

@Composable
internal fun SurvivalBattleSound(
    game: SurvivalSession?,
    answerState: SurvivalAnswerState,
    clock: () -> Float,
    introduced: Boolean,
) {
    val preferences = LocalStudyPreferences.current
    val reducedMotion = preferences.effectiveSurvivalMotion == SurvivalMotion.REDUCED
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val bank = rememberSurvivalSoundBank()

    val active = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val inCombat = game != null && game.reviewSize == 0
    val encounter = game?.id?.takeIf { inCombat && game.round == 3 && !introduced && answerState == SurvivalAnswerState.Ready }
    val submitted = (answerState as? SurvivalAnswerState.Submitting)?.commandId?.takeIf { inCombat }
    var lastSelection by rememberSaveable { mutableStateOf<String?>(null) }
    var lastRoar by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(active, submitted, encounter) {
        if (!active || lifecycle.currentState != Lifecycle.State.RESUMED) return@LaunchedEffect
        if (submitted != null && submitted != lastSelection) {
            lastSelection = submitted
            bank?.play(R.raw.survival_select)
        }
        if (encounter != null && encounter != lastRoar) {
            lastRoar = encounter
            bank?.play(R.raw.survival_roar)
        }
    }

    val turn = (answerState as? SurvivalAnswerState.Playing)?.turn
    val phase by remember(turn, clock) { derivedStateOf { turn?.phase(clock()) ?: SurvivalPhase.READY } }
    LaunchedEffect(turn, active, phase, reducedMotion) {
        if (turn == null || !active || lifecycle.currentState != Lifecycle.State.RESUMED || turn.before.reviewSize > 0) return@LaunchedEffect
        val ended = turn.victorious || turn.gameOver
        val reducedTurnFinished = reducedMotion && phase == SurvivalPhase.COMPLETE && !ended
        if ((phase == SurvivalPhase.WINDUP || reducedTurnFinished) && turn.takeCue(SurvivalCue.ANSWER)) {
            bank?.play(if (turn.feedback.correct) R.raw.survival_correct else R.raw.survival_wrong)
        }
        when (phase) {
            SurvivalPhase.CASTING -> if (turn.takeCue(SurvivalCue.CAST)) bank?.play(R.raw.survival_cast)
            SurvivalPhase.STRIKE -> if (turn.takeCue(SurvivalCue.RELEASE)) {
                val release = when (turn.strike) {
                    SurvivalStrike.CHARGE -> R.raw.survival_counter
                    SurvivalStrike.WARD -> null
                    else -> R.raw.survival_projectile
                }
                release?.let { bank?.play(it) }
            }
            SurvivalPhase.ENRAGE -> if (turn.takeCue(SurvivalCue.SCENE)) bank?.play(R.raw.survival_enrage)
            SurvivalPhase.DEFEAT -> if (turn.enemyDefeated && turn.takeCue(SurvivalCue.SCENE)) bank?.play(R.raw.survival_vanish)
            else -> Unit
        }
        if (phase >= SurvivalPhase.IMPACT && turn.takeCue(SurvivalCue.CONTACT)) {
            if (phase != SurvivalPhase.COMPLETE || !ended) {
                val sound = when {
                    turn.guarded || turn.feedback.enemyShield || turn.strike == SurvivalStrike.WARD -> R.raw.survival_shield
                    reducedTurnFinished -> null
                    turn.feedback.correct || turn.strike == SurvivalStrike.CHARGE -> R.raw.survival_strike
                    else -> R.raw.survival_counter
                }
                sound?.let { bank?.play(it) }
                if (turn.feedback.energyLost > 0 && turn.takeCue(SurvivalCue.DRAIN)) bank?.play(R.raw.survival_drain)
            }
            if (preferences.haptics && preferences.survivalHaptics) {
                haptic.performHapticFeedback(
                    if (turn.feedback.correct || turn.guarded) HapticFeedbackType.Confirm else HapticFeedbackType.Reject,
                )
            }
        }
        if (phase == SurvivalPhase.RECOVERY || reducedTurnFinished) {
            if (turn.energyGained > 0 && turn.takeCue(SurvivalCue.CHARGE)) bank?.play(R.raw.survival_energy)
        }
        if (phase == SurvivalPhase.COMPLETE && ended && turn.takeCue(SurvivalCue.RESULT)) {
            bank?.play(if (turn.victorious) R.raw.survival_victory else R.raw.survival_defeat)
        }
    }
}

@Composable
internal fun rememberSurvivalSoundBank(): SurvivalSoundBank? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = LocalStudyPreferences.current.survivalSounds
    val bank = remember(context, enabled) { if (enabled) SurvivalSoundBank(context) else null }
    DisposableEffect(bank, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) bank?.silence() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            bank?.release()
        }
    }
    return bank
}

internal class SurvivalSoundBank(context: Context) {
    private val ready = ConcurrentHashMap.newKeySet<Int>()
    private val streams = ArrayDeque<Int>()
    private val pool = SoundPool.Builder().setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
    private val samples: Map<Int, Int>

    init {
        pool.setOnLoadCompleteListener { _, sample, status -> if (status == 0) ready.add(sample) }
        samples = listOf(
            R.raw.survival_select, R.raw.survival_correct, R.raw.survival_wrong, R.raw.survival_cast,
            R.raw.survival_projectile, R.raw.survival_strike, R.raw.survival_counter, R.raw.survival_shield,
            R.raw.survival_drain, R.raw.survival_energy, R.raw.survival_roar, R.raw.survival_enrage, R.raw.survival_vanish,
            R.raw.survival_victory, R.raw.survival_defeat,
        ).associateWith { pool.load(context, it, 1) }
    }

    fun play(resource: Int) {
        val sample = samples.getValue(resource)
        if (sample !in ready) return
        if (streams.size == 3) pool.stop(streams.removeFirst())
        val stream = pool.play(sample, .42f, .42f, 1, 0, 1f)
        if (stream != 0) streams.addLast(stream)
    }

    fun silence() {
        streams.forEach(pool::stop)
        streams.clear()
    }

    fun release() = pool.release()
}
