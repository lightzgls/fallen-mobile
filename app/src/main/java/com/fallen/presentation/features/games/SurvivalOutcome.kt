package com.fallen.presentation.features.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.SurvivalMotion
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun rememberSurvivalResultReveal(game: SurvivalSession): () -> Float {
    val motion = LocalStudyPreferences.current.effectiveSurvivalMotion
    val reduced = motion == SurvivalMotion.REDUCED
    val cinematic = game.status == SurvivalStatus.WON || game.status == SurvivalStatus.LOST
    val progress = remember(game.id, game.status) { Animatable(if (reduced || !cinematic) 1f else 0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(progress, motion, lifecycle) {
        if (reduced || !cinematic) progress.snapTo(1f)
        else lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val remaining = motion.duration((1f - progress.value) * 950f)
            if (remaining > 0) progress.animateTo(1f, tween(remaining)) else progress.snapTo(1f)
        }
    }
    return remember(progress) { { progress.value } }
}

internal fun Modifier.survivalReveal(progress: () -> Float, start: Float, end: Float) = graphicsLayer {
    val shown = segment(progress(), start, end)
    alpha = shown
    translationY = 10.dp.toPx() * (1f - shown)
}

@Composable
internal fun SurvivalOutcome(game: SurvivalSession, explorer: ImageBitmap, reveal: () -> Float) {
    val won = game.status == SurvivalStatus.WON
    if (!won && game.status != SurvivalStatus.LOST) return
    val exhausted = game.questionLimitReached
    val preferences = LocalStudyPreferences.current
    val reduced = preferences.effectiveSurvivalMotion == SurvivalMotion.REDUCED
    val accent = if (won) Color(0xFFFFD889) else Color(0xFFFFAC9B)
    Box(Modifier.fillMaxWidth().heightIn(min = 186.dp).clip(MaterialTheme.shapes.large)) {
        Image(painterResource(R.drawable.survival_forest), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        val shadow = if (won) Color(0xF01E2A1A) else Color(0xF02C2227)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(shadow, shadow.copy(alpha = .55f)))))
        if (won && !reduced && preferences.survivalEffects) OutcomeSparks(Modifier.matchParentSize(), { segment(reveal(), 0f, .65f) }, accent)
        SurvivalSprite(
            SurvivalFighter.EXPLORER, explorer, if (won) 5 else if (exhausted) 0 else 4,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.43f).height(166.dp).graphicsLayer {
                val entrance = segment(reveal(), 0f, .62f)
                alpha = if (won) entrance else .72f * entrance
                translationY = if (reduced) 0f else 18.dp.toPx() * (1f - entrance)
                transformOrigin = TransformOrigin(.5f, .96f)
                rotationZ = if (won || exhausted) 0f else -21f * entrance
            },
            colorFilter = null,
        )
        Column(
            Modifier.align(Alignment.CenterStart).fillMaxWidth(.64f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(if (won) "Chiến thắng" else "Kết thúc ải", color = accent, style = MaterialTheme.typography.labelLarge)
            Text(
                if (won) "Đã hạ Boss Rồng Rêu" else if (exhausted) "Đã hết lượt trả lời" else "Đã hết tim",
                color = Color(0xFFFFF6E3), style = MaterialTheme.typography.headlineSmall,
            )
        }
    }
}

@Composable
private fun OutcomeSparks(modifier: Modifier, time: () -> Float, color: Color) {
    Canvas(modifier) {
        val progress = time()
        val origin = Offset(size.width * .77f, size.height * .39f)
        for (index in 0..8) {
            val angle = -index * .45f
            val spread = (22.dp.toPx() + 45.dp.toPx() * progress) * (1f - .036f * index)
            val center = origin + Offset(cos(angle), sin(angle)) * spread
            drawCircle(color.copy(alpha = (1f - progress) * .8f), (1.6f + index % 3 * .4f).dp.toPx(), center)
        }
    }
}
