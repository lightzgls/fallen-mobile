package com.fallen.presentation.features.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.fallen.R

@Composable
internal fun SurvivalArena(game: SurvivalSession, shown: SurvivalSession, feedback: SurvivalFeedback?) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val boss = shown.round == 3
    val enemy = if (boss) "Boss Rồng Rêu" else "Quái Rêu"
    val motion = remember { Animatable(0f) }
    LaunchedEffect(feedback) {
        motion.snapTo(0f)
        if (feedback != null) {
            motion.animateTo(1f, tween(120))
            motion.animateTo(0f, tween(220))
        }
    }

    val health = if (shown.round == game.round) game.enemyHealth else 0
    val enemyProgress = key(shown.round) {
        animateFloatAsState(health / 80f, tween(240), label = "Máu đối thủ").value
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(colors.surfaceContainerLow),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val stage = if (boss && largeText) enemy else "Vòng ${shown.round} / 3 · $enemy"
            Text(stage, color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
            Text(
                "${game.correct} / 12 câu đúng · ${game.xp} XP",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surfaceContainer))),
        ) {
            val arenaHeight = when {
                largeText -> 78.dp
                maxWidth <= 300.dp -> 96.dp
                else -> (maxWidth * 0.39f).coerceIn(105.dp, 158.dp)
            }
            Box(Modifier.fillMaxWidth().height(arenaHeight)) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 11.dp)
                        .fillMaxWidth(.85f).height(12.dp).clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = .09f)),
                )
                Row(
                    Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Image(
                        painterResource(R.drawable.survival_explorer), null,
                        Modifier.weight(.42f).fillMaxHeight()
                            .graphicsLayer {
                                translationX = motion.value * if (feedback?.correct == true) 22.dp.toPx() else -12.dp.toPx()
                            }
                            .testTag("survival_explorer"),
                        alignment = Alignment.BottomCenter,
                        contentScale = ContentScale.Fit,
                    )
                    Image(
                        painterResource(if (boss) R.drawable.survival_dragon else R.drawable.survival_moss), null,
                        Modifier.weight(.58f).fillMaxHeight(if (boss) .94f else .68f)
                            .graphicsLayer {
                                translationX = motion.value * if (feedback?.correct == true) 13.dp.toPx() else -20.dp.toPx()
                            }
                            .testTag("survival_enemy"),
                        alignment = Alignment.BottomCenter,
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
        Column(
            Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                "${"♥".repeat(game.health)}${"♡".repeat(3 - game.health)}",
                Modifier.clearAndSetSemantics { contentDescription = "${game.health} trên 3 tim" },
                color = colors.error, style = MaterialTheme.typography.titleLarge,
            )
            LinearProgressIndicator(
                progress = { enemyProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    .clearAndSetSemantics { contentDescription = "$enemy còn $health trên 80 HP" },
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
            )
            Text(
                "$health / 80 HP · Combo ${game.streak}",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
