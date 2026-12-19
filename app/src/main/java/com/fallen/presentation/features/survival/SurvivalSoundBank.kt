package com.fallen.presentation.features.survival

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.R
import com.fallen.presentation.theme.LocalStudyPreferences
import java.util.concurrent.ConcurrentHashMap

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
            R.raw.survival_correct, R.raw.survival_wrong, R.raw.survival_cast, R.raw.survival_projectile,
            R.raw.survival_strike, R.raw.survival_counter, R.raw.survival_shield, R.raw.survival_drain,
            R.raw.survival_energy, R.raw.survival_vanish, R.raw.survival_victory, R.raw.survival_defeat,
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
