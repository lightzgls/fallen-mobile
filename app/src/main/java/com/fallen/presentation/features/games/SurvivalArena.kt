package com.fallen.presentation.features.games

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val combatInk = Color(0xFFFFF6E3)
private val combatGold = Color(0xFFFFD17A)
private val combatRed = Color(0xFFFF897C)
private val combatEmber = Color(0xFFFFA65B)
private val combatMint = Color(0xFFB8EA91)
private val combatIce = Color(0xFFA7DBFF)
private val combatViolet = Color(0xFFD9B5FF)

@Composable
internal fun SurvivalArena(game: SurvivalSession, turn: SurvivalTurn?, time: Float, height: Dp) {
    val shown = turn?.before ?: game
    val phase = turn?.phase(time) ?: SurvivalPhase.READY
    val impact = phase >= SurvivalPhase.IMPACT
    val boss = shown.round == 3
    val enemy = when {
        boss -> "Boss Rồng Rêu"
        shown.round == 2 && shown.combat != null -> "Quái Rêu tinh anh"
        else -> "Quái Rêu"
    }
    val hp = turn?.enemyHpAt(phase) ?: shown.enemyHealth
    val health = turn?.playerHpAt(phase) ?: shown.health
    val preferences = LocalStudyPreferences.current
    val reducedMotion = preferences.reduceMotion
    val strongEffects = preferences.survivalEffects && !reducedMotion
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val visualSession = if (impact) game else shown
    val shownIntent = shown.combat?.intent
    val energy = visualSession.combat
    val arrival = remember(shown.id, shown.round) { Animatable(0f) }
    LaunchedEffect(arrival, reducedMotion) {
        if (reducedMotion) arrival.snapTo(1f)
        else arrival.animateTo(1f, tween(if (boss) 510 else 300))
    }
    SurvivalBattleSound(turn, phase)

    Box(Modifier.fillMaxWidth().height(height).clipToBounds().testTag("survival_battlefield")) {
        Image(
            painterResource(R.drawable.survival_forest), null, Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.025f
                scaleY = 1.025f
                translationX = 2.dp.toPx() * impactShake(turn, time, strongEffects)
            },
            contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color(0xF016221D), Color(0x0014221A), Color(0x2214221A), Color(0xCA101C16)),
        )))
        Column(Modifier.fillMaxSize()) {
            ArenaHud(shown.round, enemy, health, hp, visualSession.bossCombo, largeText, shownIntent == SurvivalIntent.FRENZY)
            FighterStage(
                Modifier.fillMaxWidth().weight(1f), boss, shown.round, turn, phase, time,
                arrival.value, reducedMotion, strongEffects,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val combo = if (largeText) "×${visualSession.streak}" else "Combo ${visualSession.streak}"
                Text(
                    "${visualSession.xp} XP · $combo",
                    Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = "${visualSession.xp} XP, combo ${visualSession.streak}"
                    },
                    color = combatInk, style = MaterialTheme.typography.labelMedium,
                )
                val intentLabel = when {
                    phase >= SurvivalPhase.DEFEAT && turn?.enemyDefeated == true -> if (boss) "Boss đã gục" else "Quái đã gục"
                    phase >= SurvivalPhase.DEFEAT && turn?.playerDefeated == true -> "Đã hết tim"
                    shownIntent == SurvivalIntent.FRENZY -> "Cuồng nộ · Hút năng lượng"
                    shownIntent == SurvivalIntent.WARD -> "Chuẩn bị dựng khiên"
                    shownIntent == SurvivalIntent.CHARGE -> "Chuẩn bị húc"
                    boss -> "Chuẩn bị phun rêu"
                    shown.round == 2 -> "Chuẩn bị ném lá"
                    else -> if (largeText) "Chuẩn bị húc" else "Quái chuẩn bị húc"
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(intentLabel, color = combatGold, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
                    if (energy != null) EnergyMeter(energy)
                }
            }
        }
        if (shown.round > 1 && phase == SurvivalPhase.READY && !reducedMotion && arrival.value < .98f) {
            val alpha = (1f - arrival.value).coerceAtMost(.85f) / .85f
            Box(
                Modifier.align(Alignment.Center).graphicsLayer { this.alpha = alpha }
                    .background(Color(0xEE14251C), MaterialTheme.shapes.medium)
                    .padding(horizontal = 17.dp, vertical = 9.dp).clearAndSetSemantics {},
            ) {
                Text(if (boss) "RỒNG RÊU XUẤT HIỆN" else "VÒNG TINH ANH", color = combatGold, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun EnergyMeter(combat: SurvivalCombat) {
    Text("Năng lượng ${combat.energy}/${combat.maxEnergy}", color = combatIce, style = MaterialTheme.typography.labelMedium)
    Row(
        Modifier.width(80.dp).padding(top = 2.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(combat.maxEnergy) { point ->
            val fill = if (point < combat.energy) combatIce else Color(0xFF43534C)
            Box(Modifier.weight(1f).height(4.dp).background(fill, CircleShape))
        }
    }
}

@Composable
private fun ArenaHud(round: Int, enemy: String, health: Int, hp: Int, bossCombo: Int?, largeText: Boolean, enraged: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(.38f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (largeText) "Bạn" else "Nhà thám hiểm", color = combatInk, style = MaterialTheme.typography.labelMedium)
            Text(
                "${"♥".repeat(health)}${"♡".repeat(3 - health)}",
                Modifier.clearAndSetSemantics { contentDescription = "$health trên 3 tim" },
                color = combatRed, style = MaterialTheme.typography.titleMedium,
            )
        }
        Column(Modifier.weight(.62f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.End) {
            val title = if (round == 3 && largeText) enemy else "Vòng $round / 3 · $enemy"
            val labelStyle = if (largeText) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
            Text(title, color = combatInk, style = labelStyle, textAlign = TextAlign.End)
            LinearProgressIndicator(
                progress = { hp / 80f },
                modifier = Modifier.fillMaxWidth().height(7.dp)
                    .clearAndSetSemantics { contentDescription = "$enemy còn $hp trên 80 HP" },
                color = if (enraged) combatViolet else combatGold, trackColor = Color(0xFF263C31),
            )
            Text("$hp / 80 HP", color = combatInk, style = MaterialTheme.typography.labelMedium)
            if (round == 3 && bossCombo != null) {
                Text("Chuỗi Boss ${bossCombo.coerceAtMost(3)} / 3", color = combatGold, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun FighterStage(
    modifier: Modifier,
    boss: Boolean,
    round: Int,
    turn: SurvivalTurn?,
    phase: SurvivalPhase,
    time: Float,
    arrival: Float,
    reducedMotion: Boolean,
    strongEffects: Boolean,
) {
    val idle = if (reducedMotion || phase != SurvivalPhase.READY) null else {
        rememberInfiniteTransition(label = "battle idle").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fighter breathing",
        )
    }
    val exhale by remember(idle) { derivedStateOf { (idle?.value ?: 0f) > .85f } }
    val explorerAtlas = SurvivalFighter.EXPLORER.loadAtlas()
    val mossAtlas = SurvivalFighter.MOSS.loadAtlas()
    val dragonAtlas = SurvivalFighter.DRAGON.loadAtlas()
    val heroAttacks = turn?.feedback?.correct == true
    val hit = phase == SurvivalPhase.IMPACT
    val color = strikeColor(turn)
    val swing = if (turn == null || reducedMotion) 0f else minOf(
        segment(time, SurvivalTurn.windupMs, turn.impactMs.toFloat()),
        1f - segment(time, turn.recoverMs.toFloat(), turn.settleMs.toFloat()),
    )
    val windup = if (turn == null || reducedMotion) 0f else {
        segment(time, 0f, SurvivalTurn.windupMs) - segment(time, SurvivalTurn.windupMs, turn.impactMs.toFloat())
    }
    val recoil = if (turn == null || reducedMotion) 0f else {
        segment(time, turn.impactMs.toFloat(), turn.recoverMs.toFloat()) -
            segment(time, turn.recoverMs.toFloat(), turn.settleMs.toFloat())
    }
    val collapse = if (turn == null) 0f else segment(time, turn.settleMs.toFloat(), turn.durationMs.toFloat())
    val heroDown = if (turn?.playerDefeated == true) collapse else 0f
    val enemyDown = if (turn?.enemyDefeated == true) collapse else 0f
    val victoryLift = if (turn?.victorious == true && !reducedMotion) sin(PI.toFloat() * collapse) else 0f
    val shake = impactShake(turn, time, strongEffects)
    val flash = if (hit && strongEffects) ColorFilter.tint(color.copy(alpha = .55f), BlendMode.SrcAtop) else null
    val explorerFrame = when {
        phase >= SurvivalPhase.DEFEAT && turn?.victorious == true -> 5
        phase >= SurvivalPhase.IMPACT && turn != null && turn.healthLost > 0 &&
            (phase < SurvivalPhase.DEFEAT || turn.playerDefeated) -> 4
        heroAttacks && phase == SurvivalPhase.WINDUP -> 2
        heroAttacks && phase in SurvivalPhase.STRIKE..SurvivalPhase.IMPACT -> 3
        exhale -> 1
        else -> 0
    }
    val enemyFrame = when {
        phase >= SurvivalPhase.DEFEAT && turn?.enemyDefeated == true -> 5
        heroAttacks && phase in SurvivalPhase.IMPACT..SurvivalPhase.RECOVERY -> 4
        !heroAttacks && phase == SurvivalPhase.WINDUP -> if (boss) 2 else 1
        !heroAttacks && phase in SurvivalPhase.STRIKE..SurvivalPhase.IMPACT -> when {
            boss || turn?.strike == SurvivalStrike.LEAF -> 3
            turn?.strike == SurvivalStrike.WARD -> 1
            else -> 2
        }
        boss && exhale -> 1
        round == 2 && phase == SurvivalPhase.READY -> 3
        else -> 0
    }

    BoxWithConstraints(modifier.clipToBounds()) {
        val width = maxWidth
        val enemyMovement = when (turn?.strike) {
            SurvivalStrike.CHARGE -> width * .31f
            SurvivalStrike.WARD -> 0.dp
            SurvivalStrike.LEAF -> width * .07f
            else -> width * .045f
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = 6.dp.toPx() * shake }) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0x4D405748), Color(0x2915251F))),
            ))
            FighterShadow(Modifier.align(Alignment.BottomStart).padding(start = 15.dp), width * .38f, 1f - heroDown)
            FighterShadow(Modifier.align(Alignment.BottomEnd).padding(end = 11.dp), width * .41f, arrival * (1f - enemyDown))
            SurvivalSprite(
                SurvivalFighter.EXPLORER, explorerAtlas, explorerFrame,
                Modifier.align(Alignment.BottomStart).width(width * .47f).fillMaxHeight()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(.50f, .98f)
                        val breath = idle?.value ?: 0f
                        val knocked = if ((turn?.healthLost ?: 0) > 0) recoil else 0f
                        translationX = if (heroAttacks) width.toPx() * (.14f * swing - .022f * windup) else -16.dp.toPx() * knocked
                        translationY = if (reducedMotion) 0f else 32.dp.toPx() * heroDown - 19.dp.toPx() * victoryLift
                        val attackTilt = if (heroAttacks) 10f * (swing - windup) else 0f
                        rotationZ = if (reducedMotion) 0f else attackTilt + 1.5f * breath - 9f * knocked - 39f * heroDown
                        scaleY = 1f + .028f * breath - .12f * knocked
                        alpha = 1f - .62f * heroDown
                    }.testTag("survival_explorer"),
                colorFilter = flash?.takeIf { (turn?.healthLost ?: 0) > 0 },
            )
            SurvivalSprite(
                if (boss) SurvivalFighter.DRAGON else SurvivalFighter.MOSS,
                if (boss) dragonAtlas else mossAtlas,
                enemyFrame,
                Modifier.align(Alignment.BottomEnd).width(width * if (boss) .61f else .49f)
                    .fillMaxHeight(if (boss) 1f else .91f)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(.50f, .98f)
                        val breath = idle?.value ?: 0f
                        val enter = if (reducedMotion) 0f else 44.dp.toPx() * (1f - arrival)
                        translationX = enter + if (heroAttacks) 20.dp.toPx() * recoil
                            else -enemyMovement.toPx() * swing + 10.dp.toPx() * windup
                        translationY = if (reducedMotion) 0f else 8.dp.toPx() * enemyDown
                        rotationZ = if (reducedMotion) 0f else
                            if (heroAttacks) 14f * recoil else -12f * swing + 8f * windup
                        scaleX = if (round == 2) 1.06f + .025f * breath else 1f + .012f * breath
                        val squeeze = if (heroAttacks) recoil else .65f * windup
                        scaleY = 1f + .035f * breath - .13f * squeeze
                        alpha = arrival * (1f - .72f * enemyDown)
                    }.testTag("survival_enemy"),
                colorFilter = flash?.takeIf { heroAttacks },
            )
            if (turn != null && !reducedMotion) StrikeEffects(Modifier.fillMaxSize(), turn, time, color)
            if (turn != null && phase >= SurvivalPhase.IMPACT) {
                val fade = if (reducedMotion) 0f else segment(time, turn.impactMs + 250f, turn.impactMs + 670f)
                val rise = if (reducedMotion) 0f else segment(time, turn.impactMs.toFloat(), turn.impactMs + 530f)
                Text(
                    when {
                        heroAttacks -> "−${turn.damage} HP"
                        turn.guarded -> "Chặn đòn"
                        turn.feedback.relaxedSave -> "Giữ 1 tim"
                        turn.strike == SurvivalStrike.WARD -> "Dựng khiên"
                        turn.feedback.energyLost > 0 -> "−1 tim · −${turn.feedback.energyLost} NL"
                        else -> "−1 tim"
                    },
                    modifier = Modifier.align(if (heroAttacks || turn.strike == SurvivalStrike.WARD) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 25.dp)
                        .graphicsLayer { translationY = -29.dp.toPx() * rise; alpha = 1f - fade }
                        .clearAndSetSemantics {},
                    color = color, style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }
}

@Composable
private fun FighterShadow(modifier: Modifier, width: Dp, opacity: Float) {
    Box(modifier.width(width).height(10.dp).graphicsLayer { alpha = opacity }.background(Color(0x8209130E), CircleShape))
}

private fun strikeColor(turn: SurvivalTurn?): Color = when {
    turn?.feedback?.skillTriggered == SurvivalSkill.FIRE -> combatEmber
    turn?.guarded == true -> combatGold
    turn?.strike == SurvivalStrike.WARD -> combatIce
    turn?.strike == SurvivalStrike.FRENZY -> combatViolet
    turn?.strike == SurvivalStrike.LEAF || turn?.strike == SurvivalStrike.BREATH -> combatMint
    turn?.strike == SurvivalStrike.RECALL -> combatIce
    turn?.strike == SurvivalStrike.SPELL || turn?.strike == SurvivalStrike.SYNONYM -> combatViolet
    turn?.strike == SurvivalStrike.GAP -> combatMint
    turn?.strike == SurvivalStrike.TRANSLATE -> combatEmber
    turn?.feedback?.correct == true -> combatGold
    else -> combatRed
}

@Composable
private fun StrikeEffects(modifier: Modifier, turn: SurvivalTurn, time: Float, color: Color) {
    Canvas(modifier) {
        val hero = turn.feedback.correct
        val start = Offset(size.width * if (hero) .39f else .70f, size.height * .52f)
        val ward = turn.strike == SurvivalStrike.WARD
        val target = Offset(size.width * if (hero || ward) .72f else .25f, size.height * .61f)
        if (!ward && turn.strike != SurvivalStrike.CHARGE && time in SurvivalTurn.windupMs..turn.impactMs.toFloat()) {
            val travel = ((time - SurvivalTurn.windupMs) / (turn.impactMs - SurvivalTurn.windupMs)).coerceIn(0f, 1f)
            drawProjectile(turn.strike, start, target, travel, color)
        }
        val fade = 1f - segment(time, turn.impactMs.toFloat(), turn.impactMs + 220f)
        if (time >= turn.impactMs && fade > 0f) {
            val radius = 12.dp.toPx() + 19.dp.toPx() * (1f - fade)
            drawCircle(color.copy(alpha = fade * .32f), radius, target)
            if (ward || turn.guarded || turn.feedback.relaxedSave) {
                drawCircle(color.copy(alpha = fade), radius + 5.dp.toPx(), target, style = Stroke(2.dp.toPx()))
                return@Canvas
            }
            for (index in 0..6) {
                val angle = index * 2.0 * PI / 7.0
                val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawLine(color.copy(alpha = fade), target + dir * radius, target + dir * (radius + 10.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawProjectile(
    strike: SurvivalStrike,
    start: Offset,
    target: Offset,
    travel: Float,
    color: Color,
) {
    val path = target - start
    val tip = start + path * travel
    val tail = start + path * (travel - .28f).coerceAtLeast(0f)
    val bend = sin(PI.toFloat() * travel)
    val thickness = 2.dp.toPx()
    when (strike) {
        SurvivalStrike.TRANSLATE -> {
            val rise = Offset(0f, 16.dp.toPx() * bend)
            val arc = Path().apply {
                moveTo(tail.x, tail.y)
                quadraticTo(tip.x - 12.dp.toPx(), tip.y - 2f * rise.y, tip.x, tip.y - rise.y)
            }
            drawPath(arc, color, style = Stroke(2f * thickness, cap = StrokeCap.Round))
        }
        SurvivalStrike.GAP, SurvivalStrike.SYNONYM -> {
            val distance = if (strike == SurvivalStrike.GAP) 12.dp.toPx() * (1f - travel) else 17.dp.toPx() * bend
            val offset = Offset(0f, distance)
            for (side in -1..1 step 2) {
                val point = tip + offset * side.toFloat()
                drawLine(color.copy(alpha = .44f), tail, point, 2f * thickness, StrokeCap.Round)
                drawCircle(color, 2f * thickness, point)
            }
        }
        SurvivalStrike.RECALL -> {
            val diameter = 18.dp.toPx()
            for (echo in 0..2) {
                drawArc(
                    color.copy(alpha = 1f - echo * .25f), -58f, 116f, false,
                    topLeft = tip - Offset(diameter * (.5f + .34f * echo), diameter * .5f),
                    size = Size(diameter, diameter), style = Stroke(thickness, cap = StrokeCap.Round),
                )
            }
        }
        SurvivalStrike.SPELL -> {
            for (index in 0..3) {
                val offset = (travel - index * .065f).coerceAtLeast(0f)
                val point = start + path * offset + Offset(0f, sin(index.toFloat() * 1.6f) * 8.dp.toPx() * bend)
                drawCircle(color.copy(alpha = 1f - .19f * index), (4.8f - index * .7f).dp.toPx(), point)
            }
        }
        else -> {
            val width = if (strike == SurvivalStrike.BREATH || strike == SurvivalStrike.FRENZY) 14.dp.toPx() else 6.dp.toPx()
            drawLine(color.copy(alpha = .44f), tail, tip, width, StrokeCap.Round)
            val core = Path().apply {
                moveTo(tip.x, tip.y - 7.dp.toPx())
                lineTo(tip.x + 12.dp.toPx(), tip.y)
                lineTo(tip.x, tip.y + 7.dp.toPx())
                lineTo(tip.x - 12.dp.toPx(), tip.y)
                close()
            }
            drawPath(core, color)
        }
    }
}

private fun segment(time: Float, from: Float, to: Float) =
    FastOutSlowInEasing.transform(((time - from) / (to - from)).coerceIn(0f, 1f))

private fun impactShake(turn: SurvivalTurn?, time: Float, enabled: Boolean): Float {
    if (!enabled || turn == null) return 0f
    val offset = time - turn.impactMs
    if (offset !in 0f..106f) return 0f
    return (1f - offset / 106f) * sin(offset / 11f)
}
