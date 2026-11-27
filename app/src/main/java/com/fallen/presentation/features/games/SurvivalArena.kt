package com.fallen.presentation.features.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    val health = if (shown.round == game.round) game.enemyHealth else 0
    val damage = (shown.enemyHealth - health).coerceAtLeast(0)
    val heartsLost = (shown.health - game.health).coerceAtLeast(0)
    val motion = remember { Animatable(0f) }
    LaunchedEffect(shown.question?.id, feedback) {
        motion.snapTo(0f)
        if (feedback != null) motion.animateTo(1f, tween(440, easing = LinearEasing))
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
                                if (feedback != null) {
                                    translationX = if (feedback.correct) {
                                        28.dp.toPx() * strike(motion.value)
                                    } else {
                                        -15.dp.toPx() * recoil(motion.value)
                                    }
                                }
                            }
                            .testTag("survival_explorer"),
                        alignment = Alignment.BottomCenter,
                        contentScale = ContentScale.Fit,
                    )
                    Image(
                        painterResource(if (boss) R.drawable.survival_dragon else R.drawable.survival_moss), null,
                        Modifier.weight(.58f).fillMaxHeight(if (boss) .94f else .68f)
                            .graphicsLayer {
                                if (feedback != null) {
                                    translationX = if (feedback.correct) {
                                        18.dp.toPx() * recoil(motion.value)
                                    } else {
                                        -25.dp.toPx() * strike(motion.value)
                                    }
                                }
                            }
                            .testTag("survival_enemy"),
                        alignment = Alignment.BottomCenter,
                        contentScale = ContentScale.Fit,
                    )
                }
                if (damage > 0 || heartsLost > 0) {
                    val hitEnemy = damage > 0
                    Surface(
                        color = if (hitEnemy) colors.tertiaryContainer else colors.errorContainer,
                        contentColor = if (hitEnemy) colors.onTertiaryContainer else colors.onErrorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.align(if (hitEnemy) Alignment.TopEnd else Alignment.TopStart)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .clearAndSetSemantics { },
                    ) {
                        Text(
                            if (hitEnemy) "−$damage HP" else "−$heartsLost tim",
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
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
                progress = {
                    val impact = if (feedback == null) 1f else segment(motion.value, .27f, .75f)
                    (shown.enemyHealth - damage * impact) / 80f
                },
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

private fun segment(time: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((time - from) / (to - from)).coerceIn(0f, 1f))

private fun strike(time: Float): Float = segment(time, 0f, .27f) - segment(time, .30f, .9f)

private fun recoil(time: Float): Float = segment(time, .27f, .43f) - segment(time, .46f, 1f)
