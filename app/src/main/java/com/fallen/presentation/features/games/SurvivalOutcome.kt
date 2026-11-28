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
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun SurvivalOutcome(game: SurvivalSession, explorer: ImageBitmap) {
    val won = game.status == SurvivalStatus.WON
    if (!won && game.status != SurvivalStatus.LOST) return
    val preferences = LocalStudyPreferences.current
    val reduced = preferences.reduceMotion
    val entrance = remember(game.id, game.status) { Animatable(if (reduced) 1f else 0f) }
    val accent = if (won) Color(0xFFFFD889) else Color(0xFFFFAC9B)
    LaunchedEffect(entrance, reduced) {
        if (reduced) entrance.snapTo(1f) else entrance.animateTo(1f, tween(if (won) 680 else 480))
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 186.dp).clip(MaterialTheme.shapes.large)) {
        Image(painterResource(R.drawable.survival_forest), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        val shadow = if (won) Color(0xF01E2A1A) else Color(0xF02C2227)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(shadow, shadow.copy(alpha = .55f)))))
        if (won && !reduced && preferences.survivalEffects) OutcomeSparks(Modifier.matchParentSize(), { entrance.value }, accent)
        SurvivalSprite(
            SurvivalFighter.EXPLORER, explorer, if (won) 5 else 4,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.43f).height(166.dp).graphicsLayer {
                alpha = if (won) entrance.value else .72f * entrance.value
                translationY = if (reduced) 0f else 18.dp.toPx() * (1f - entrance.value)
                transformOrigin = TransformOrigin(.5f, .96f)
                rotationZ = if (won) 0f else -21f * entrance.value
            },
            colorFilter = null,
        )
        Column(
            Modifier.align(Alignment.CenterStart).fillMaxWidth(.64f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(if (won) "Chiến thắng" else "Kết thúc ải", color = accent, style = MaterialTheme.typography.labelLarge)
            Text(
                if (won) "Đã hạ Boss Rồng Rêu" else "Đã hết tim",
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
