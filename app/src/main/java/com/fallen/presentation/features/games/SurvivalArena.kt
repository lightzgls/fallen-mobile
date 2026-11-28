package com.fallen.presentation.features.games

import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences

private const val impactAt = .38f
private val combatInk = Color(0xFFFFF6E3)
private val combatGold = Color(0xFFFFD17A)
private val combatRed = Color(0xFFFF897C)
private val combatEmber = Color(0xFFFFA65B)

@Composable
internal fun SurvivalArena(game: SurvivalSession, before: SurvivalSession, feedback: SurvivalFeedback?, time: Float) {
    val boss = before.round == 3
    val enemy = if (boss) "Boss Rồng Rêu" else "Quái Rêu"
    val enemyHealth = if (before.round == game.round) game.enemyHealth else 0
    val damage = before.enemyHealth - enemyHealth
    val enemyDown = feedback?.correct == true && enemyHealth == 0
    val playerDown = feedback?.correct == false && game.health == 0
    val guarded = feedback?.skillTriggered == SurvivalSkill.GUARD
    val damagedEnemy = feedback?.correct == true
    val impactColor = when {
        feedback?.skillTriggered == SurvivalSkill.FIRE -> combatEmber
        damagedEnemy || guarded -> combatGold
        else -> combatRed
    }
    val hit = feedback != null && time >= impactAt
    val impact = if (feedback == null) 0f else segment(time, impactAt, .62f)
    val visibleHealth = if (hit) game.health - if (feedback?.healed == true) 1 else 0 else before.health
    val displayedHp = ((before.enemyHealth - damage * impact) + .5f).toInt()
    val reducedMotion = LocalStudyPreferences.current.reduceMotion
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val idle = if (reducedMotion || feedback != null) null else idleMotion()
    val arrival = remember(before.id, before.round) { Animatable(0f) }
    LaunchedEffect(arrival, reducedMotion) {
        if (reducedMotion) arrival.snapTo(1f) else arrival.animateTo(1f, tween(280))
    }
    BattleSound(before.question?.id, hit, feedback?.correct)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        val height = if (largeText) 230.dp else (width * .68f).coerceIn(225.dp, 310.dp)
        val lunge = width * .31f
        Box(Modifier.fillMaxWidth().height(height).testTag("survival_battlefield")) {
            Image(painterResource(R.drawable.survival_forest), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xEA101F19), Color(0x2214221A), Color(0x0014221A), Color(0xA0112017))),
                ),
            )
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(.38f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (largeText) "Bạn" else "Nhà thám hiểm", color = combatInk, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "${"♥".repeat(visibleHealth)}${"♡".repeat(3 - visibleHealth)}",
                            Modifier.clearAndSetSemantics { contentDescription = "$visibleHealth trên 3 tim" },
                            color = combatRed, style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Column(Modifier.weight(.62f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.End) {
                        val title = if (boss && largeText) enemy else "Vòng ${before.round} / 3 · $enemy"
                        val labelStyle = if (largeText) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                        Text(title, color = combatInk, style = labelStyle, textAlign = TextAlign.End)
                        LinearProgressIndicator(
                            progress = { displayedHp / 80f },
                            modifier = Modifier.fillMaxWidth().height(7.dp)
                                .clearAndSetSemantics { contentDescription = "$enemy còn $displayedHp trên 80 HP" },
                            color = combatGold, trackColor = Color(0xFF263C31),
                        )
                        Text("$displayedHp / 80 HP", color = combatInk, style = MaterialTheme.typography.labelMedium)
                        val combo = (if (hit) game else before).bossCombo
                        if (boss && combo != null) {
                            Text("Chuỗi Boss ${combo.coerceAtMost(3)} / 3", color = combatGold, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                val travel = if (reducedMotion || feedback == null) 0f else segment(time, .05f, impactAt) - segment(time, .49f, .85f)
                val recoil = if (reducedMotion || feedback == null) 0f else segment(time, impactAt, .51f) - segment(time, .57f, .77f)
                val defeat = if (hit && (enemyDown || playerDown)) segment(time, .62f, .98f) else 0f
                Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().padding(horizontal = 4.dp)) {
                    Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp).width(width * .33f).height(9.dp)
                        .graphicsLayer { alpha = if (playerDown) 1f - defeat else 1f }
                        .background(Color(0x640A1812), CircleShape))
                    Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp).width(width * .37f).height(9.dp)
                        .graphicsLayer { alpha = arrival.value * (if (enemyDown) 1f - defeat else 1f) }
                        .background(Color(0x640A1812), CircleShape))
                    Image(
                        painterResource(R.drawable.survival_explorer), null,
                        Modifier.align(Alignment.BottomStart).width(width * .42f).fillMaxHeight()
                            .graphicsLayer {
                                translationX = if (damagedEnemy) lunge.toPx() * travel else if (guarded) 0f else -16.dp.toPx() * recoil
                                rotationZ = if (damagedEnemy) 12f * travel else if (guarded) -4f * recoil else -11f * recoil
                                translationY = -3.dp.toPx() * (idle?.value ?: 0f)
                                if (playerDown) {
                                    alpha = 1f - defeat
                                    if (!reducedMotion) translationY = 22.dp.toPx() * defeat
                                }
                            }.testTag("survival_explorer"),
                        alignment = Alignment.BottomCenter, contentScale = ContentScale.Fit,
                    )
                    Image(
                        painterResource(if (boss) R.drawable.survival_dragon else R.drawable.survival_moss), null,
                        Modifier.align(Alignment.BottomEnd).width(width * .51f).fillMaxHeight(if (boss) 1f else .83f)
                            .graphicsLayer {
                                translationX = if (feedback?.correct == false) -lunge.toPx() * travel else 19.dp.toPx() * recoil
                                if (!reducedMotion) translationX += 38.dp.toPx() * (1f - arrival.value)
                                rotationZ = if (feedback?.correct == false) -14f * travel else 13f * recoil
                                translationY = -4.dp.toPx() * (idle?.value ?: 0f)
                                scaleY = 1f - if (feedback?.correct == true) .12f * recoil else 0f
                                alpha = arrival.value * (if (enemyDown) 1f - defeat else 1f)
                                if (enemyDown) {
                                    if (!reducedMotion) translationY = 22.dp.toPx() * defeat
                                }
                            }.testTag("survival_enemy"),
                        alignment = Alignment.BottomCenter, contentScale = ContentScale.Fit,
                    )
                    if (hit && !reducedMotion && time < .68f) {
                        ImpactBurst(Modifier.fillMaxSize(), damagedEnemy, impactColor, time)
                    }
                    if (hit) {
                        Text(
                            when {
                                damagedEnemy -> "−$damage HP"
                                guarded -> "Chặn đòn"
                                else -> "−1 tim"
                            },
                            Modifier.align(if (damagedEnemy) Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(horizontal = 26.dp),
                            color = impactColor,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val score = if (hit) game else before
                    val combo = if (largeText) "×${score.streak}" else "Combo ${score.streak}"
                    Text(
                        "${score.xp} XP · $combo",
                        Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${score.xp} XP, combo ${score.streak}" },
                        color = combatInk, style = MaterialTheme.typography.labelMedium,
                    )
                    val intent = when {
                        enemyDown && hit -> if (boss) "Boss đã gục" else "Quái đã gục"
                        playerDown && hit -> "Đã hết tim"
                        else -> if (largeText) "Phản công" else "Quái chờ phản công"
                    }
                    Text(intent, Modifier.weight(1f), color = combatGold, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun idleMotion(): State<Float> =
    rememberInfiniteTransition(label = "battle idle").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sprite breathing",
    )

@Composable
private fun ImpactBurst(modifier: Modifier, enemy: Boolean, color: Color, time: Float) {
    Canvas(modifier) {
        val fade = 1f - segment(time, impactAt, .68f)
        val origin = Offset(size.width * if (enemy) .61f else .39f, size.height * .67f)
        val ink = color.copy(alpha = fade)
        drawCircle(ink.copy(alpha = fade * .42f), radius = 16.dp.toPx() * (1f - fade * .3f), center = origin)
        for (index in 0..5) {
            val angle = index * Math.PI / 3.0
            val ray = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
            drawLine(ink, origin + ray * 8.dp.toPx(), origin + ray * 26.dp.toPx(), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun BattleSound(questionId: String?, hit: Boolean, correct: Boolean?) {
    val context = LocalContext.current
    val sound = remember(context) {
        SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
    }
    val strike = remember(sound) { sound.load(context, R.raw.survival_strike, 1) }
    val counter = remember(sound) { sound.load(context, R.raw.survival_counter, 1) }
    DisposableEffect(sound) { onDispose { sound.release() } }
    LaunchedEffect(questionId, hit) {
        if (hit && correct != null) sound.play(if (correct) strike else counter, .48f, .48f, 1, 0, 1f)
    }
}

private fun segment(time: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((time - from) / (to - from)).coerceIn(0f, 1f))
