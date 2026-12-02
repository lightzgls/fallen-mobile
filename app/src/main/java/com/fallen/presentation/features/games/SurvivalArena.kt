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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fallen.R
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.SurvivalMotion
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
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
internal fun SurvivalArena(
    game: SurvivalSession,
    turn: SurvivalTurn?,
    time: () -> Float,
    height: Dp,
    introduced: Boolean = false,
    onIntroduced: (String, Int) -> Unit = { _, _ -> },
    art: SurvivalArt = rememberSurvivalArt(),
    onBookPosition: ((Offset) -> Unit)? = null,
) {
    val shown = turn?.before ?: game
    val phase by remember(turn, time) { derivedStateOf { turn?.phase(time()) ?: SurvivalPhase.READY } }
    val encounterFinished = phase >= SurvivalPhase.DEFEAT && turn?.let { it.gameOver || it.enemyDefeated } == true
    val impact = phase >= SurvivalPhase.IMPACT
    val boss = shown.round == 3
    val bossEntering = boss && !introduced && phase == SurvivalPhase.READY
    val enemy = when {
        boss -> "Boss Rồng Rêu"
        shown.round == 2 && shown.combat != null -> "Quái Rêu tinh anh"
        else -> "Quái Rêu"
    }
    val hp = turn?.enemyHpAt(phase) ?: shown.enemyHealth
    val health = turn?.playerHpAt(phase) ?: shown.health
    val enemyDown = hp == 0 && turn?.enemyDefeated == true
    val preferences = LocalStudyPreferences.current
    val motion = preferences.effectiveSurvivalMotion
    val reducedMotion = motion == SurvivalMotion.REDUCED
    val strongEffects = preferences.survivalEffects && !reducedMotion
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val spriteInset = with(LocalDensity.current) { 6.dp.toPx() }
    val visualSession = if (impact) turn?.after ?: shown else shown
    val enraged = shown.bossPhase == SurvivalBossPhase.ENRAGED ||
        shown.combat?.intent == SurvivalIntent.FRENZY || (turn?.bossEnraged == true && phase >= SurvivalPhase.ENRAGE)
    val shownIntent = when {
        encounterFinished || enemyDown -> null
        enraged && phase >= SurvivalPhase.ENRAGE -> visualSession.combat?.intent
        else -> shown.combat?.intent
    }
    val energy = visualSession.combat
    val arrival = remember(shown.id, shown.round) { Animatable(if (introduced) 1f else 0f) }
    val arrivalProgress = remember(arrival) { { arrival.value } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val finishIntro by rememberUpdatedState(onIntroduced)
    LaunchedEffect(arrival, motion, introduced, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (introduced) {
                arrival.snapTo(1f)
            } else {
                if (reducedMotion) arrival.snapTo(1f)
                else if (arrival.value < 1f) {
                    val duration = if (boss) 1240f else 350f
                    arrival.animateTo(1f, tween(motion.duration(duration * (1f - arrival.value))))
                }
                finishIntro(shown.id, shown.round)
            }
        }
    }

    Box(Modifier.fillMaxWidth().height(height).clipToBounds().testTag("survival_battlefield")) {
        Image(
            painterResource(R.drawable.survival_forest), null, Modifier.fillMaxSize().graphicsLayer {
                val entrance = if (bossEntering && !reducedMotion) 1f - arrival.value else 0f
                val punch = if (strongEffects && turn?.heavyImpact == true) {
                    1f - segment(time(), turn.impactMs.toFloat(), turn.recoverMs + 110f)
                } else 0f
                val contact = if (turn != null && time() >= turn.impactMs) punch else 0f
                if (bossEntering) transformOrigin = TransformOrigin(.73f, .56f)
                scaleX = 1.025f + .085f * entrance + .023f * contact
                scaleY = scaleX
                translationX = 2.dp.toPx() * impactShake(turn, time(), strongEffects) +
                    5.dp.toPx() * entrance * sin(12f * arrival.value)
            },
            contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color(0xF016221D), Color(0x0014221A), Color(0x2214221A), Color(0xCA101C16)),
        )))
        if (bossEntering || enraged) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = if (bossEntering && !reducedMotion) .78f * (1f - arrival.value) else if (enraged) .43f else 0f
            }.background(Brush.horizontalGradient(listOf(Color(0xDF122018), Color.Transparent, Color(0x99A762AF)))))
        }
        Column(Modifier.fillMaxSize()) {
            ArenaHud(shown, enemy, health, hp, visualSession.bossBonus, largeText, enraged) {
                if (bossEntering && !reducedMotion) segment(arrival.value, .26f, .76f) else 1f
            }
            val stage = Modifier.fillMaxWidth().weight(1f)
            val anchoredStage = if (onBookPosition == null) stage else stage.onGloballyPositioned {
                val area = Size(it.size.width.toFloat(), it.size.height.toFloat())
                onBookPosition(it.localToRoot(area.heroBook(art.explorer, spriteInset, casting = true)))
            }
            FighterStage(
                anchoredStage, boss, shown.round, turn, phase, time,
                arrivalProgress, reducedMotion, strongEffects, shownIntent, (energy?.shieldTurns ?: 0) > 0,
                enraged, bossEntering, art,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val combo = if (largeText) "×${visualSession.streak}" else "Combo ${visualSession.streak}"
                Column(Modifier.weight(1f)) {
                    Text(
                        "${visualSession.xp} XP · $combo",
                        Modifier.clearAndSetSemantics { contentDescription = "${visualSession.xp} XP, combo ${visualSession.streak}" },
                        color = combatInk, style = MaterialTheme.typography.labelMedium,
                    )
                    val shield = energy?.shieldTurns ?: 0
                    if (shield > 0) Text("Khiên · $shield lượt", color = combatIce, style = MaterialTheme.typography.labelMedium)
                    visualSession.questionsLeft?.let { remaining ->
                        Text("Còn $remaining lượt", color = combatInk, style = MaterialTheme.typography.labelMedium)
                    }
                }
                val intentLabel = when {
                    phase >= SurvivalPhase.DEFEAT && turn?.after?.questionLimitReached == true -> "Đã hết lượt"
                    enemyDown -> if (boss) "Boss đã gục" else "Quái đã gục"
                    phase >= SurvivalPhase.DEFEAT && turn?.playerDefeated == true -> "Đã hết tim"
                    shownIntent == SurvivalIntent.FRENZY -> "Cuồng nộ · Hút năng lượng"
                    shownIntent == SurvivalIntent.WARD -> "Chuẩn bị dựng khiên"
                    shownIntent == SurvivalIntent.CHARGE -> "Chuẩn bị húc"
                    shownIntent == SurvivalIntent.LEAF -> if (boss) "Chuẩn bị bắn đạn rêu" else "Chuẩn bị ném lá"
                    boss -> "Chuẩn bị phun rêu"
                    shown.round == 2 -> "Chuẩn bị ném lá"
                    else -> if (largeText) "Chuẩn bị húc" else "Quái chuẩn bị húc"
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    val intentColor = when (shownIntent) {
                        SurvivalIntent.FRENZY -> combatViolet
                        SurvivalIntent.CHARGE -> combatEmber
                        SurvivalIntent.WARD -> combatMint
                        else -> combatGold
                    }
                    val compactIntent = if (largeText) when (intentLabel) {
                        "Cuồng nộ · Hút năng lượng" -> "Hút năng lượng"
                        "Chuẩn bị dựng khiên" -> "Dựng khiên"
                        "Chuẩn bị phun rêu" -> "Phun rêu"
                        "Chuẩn bị bắn đạn rêu" -> "Bắn đạn rêu"
                        "Chuẩn bị ném lá" -> "Ném lá"
                        "Chuẩn bị húc", "Quái chuẩn bị húc" -> "Húc"
                        else -> intentLabel
                    } else intentLabel
                    val intentSemantics = if (compactIntent == intentLabel) Modifier
                        else Modifier.clearAndSetSemantics { contentDescription = intentLabel }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (shownIntent != null && !encounterFinished) {
                            val icon = when (shownIntent) {
                                SurvivalIntent.CHARGE -> AppIcon.Back
                                SurvivalIntent.LEAF -> AppIcon.Send
                                SurvivalIntent.WARD -> AppIcon.Saved
                                SurvivalIntent.BREATH -> AppIcon.Listen
                                SurvivalIntent.FRENZY -> AppIcon.Play
                            }
                            FallenIcon(icon, Modifier.size(15.dp), tint = intentColor)
                        }
                        Text(
                            compactIntent, intentSemantics,
                            color = intentColor, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End,
                        )
                    }
                    if (energy != null) EnergyMeter(energy)
                }
            }
        }
        val sceneLabel = when {
            !introduced && shown.round > 1 && phase == SurvivalPhase.READY ->
                if (boss) "RỒNG RÊU XUẤT HIỆN" else "VÒNG TINH ANH"
            phase == SurvivalPhase.ENRAGE -> "CUỒNG NỘ"
            phase == SurvivalPhase.DEFEAT && turn?.victorious == true -> "BOSS DEFEATED"
            phase == SurvivalPhase.DEFEAT && turn?.after?.questionLimitReached == true -> "HẾT LƯỢT"
            phase == SurvivalPhase.DEFEAT && turn?.playerDefeated == true -> "HẾT SINH MẠNG"
            phase == SurvivalPhase.DEFEAT && turn?.nextRound != null -> "WAVE CLEARED"
            else -> null
        }
        if (sceneLabel != null) {
            Box(
                Modifier.align(Alignment.Center).graphicsLayer {
                    if (!reducedMotion) {
                        if (phase == SurvivalPhase.READY) {
                            alpha = 1f - segment(arrival.value, .76f, 1f)
                        } else if (turn != null) {
                            val entered = segment(time(), turn.settleMs.toFloat(), turn.settleMs + 110f)
                            alpha = entered
                            translationY = (1f - entered) * 14.dp.toPx()
                        }
                    }
                }
                    .background(Color(0xEE14251C), MaterialTheme.shapes.medium)
                    .padding(horizontal = 17.dp, vertical = 9.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(sceneLabel, color = if (phase == SurvivalPhase.ENRAGE) combatViolet else combatGold,
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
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
private fun ArenaHud(
    game: SurvivalSession, enemy: String, health: Int, hp: Int, bossBonus: SurvivalBossBonus?, largeText: Boolean, enraged: Boolean,
    enemyReveal: () -> Float,
) {
    val round = game.round
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(.38f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val player = when {
                largeText && round == 3 -> "Bạn · $health/${game.maxHealth}"
                largeText -> "Bạn"
                else -> "Nhà thám hiểm"
            }
            Text(player, color = combatInk, style = MaterialTheme.typography.labelMedium)
            Text(
                "${"♥".repeat(health)}${"♡".repeat(game.maxHealth - health)}",
                Modifier.clearAndSetSemantics { contentDescription = "$health trên ${game.maxHealth} tim" },
                color = combatRed, style = MaterialTheme.typography.titleMedium,
            )
        }
        Column(
            Modifier.weight(.62f).graphicsLayer { alpha = enemyReveal() },
            verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.End,
        ) {
            val title = if (round == 3 && largeText) enemy else "Vòng $round / 3 · $enemy"
            val labelStyle = if (largeText) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
            Text(title, color = combatInk, style = labelStyle, textAlign = TextAlign.End)
            LinearProgressIndicator(
                progress = { hp.toFloat() / game.enemyMaxHealth },
                modifier = Modifier.fillMaxWidth().height(7.dp)
                    .clearAndSetSemantics { contentDescription = "$enemy còn $hp trên ${game.enemyMaxHealth} HP" },
                color = if (enraged) combatViolet else combatGold, trackColor = Color(0xFF263C31),
            )
            Text(
                if (enraged && hp > 0) "$hp / ${game.enemyMaxHealth} HP · Cuồng nộ" else "$hp / ${game.enemyMaxHealth} HP",
                color = if (enraged && hp > 0) combatViolet else combatInk,
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End,
            )
            if (round == 3 && bossBonus != null) {
                val label = when {
                    bossBonus.earned -> "Thưởng Boss · Đã đạt"
                    hp == 0 -> "Thưởng Boss · Chưa đạt"
                    else -> "Thưởng Boss ${bossBonus.progress}/${bossBonus.target}"
                }
                Text(label, color = combatGold, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End)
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
    time: () -> Float,
    arrival: () -> Float,
    reducedMotion: Boolean,
    strongEffects: Boolean,
    intent: SurvivalIntent?,
    shielded: Boolean,
    enraged: Boolean,
    bossEntering: Boolean,
    art: SurvivalArt,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val idle = if (reducedMotion || phase != SurvivalPhase.READY || lifecycleState != Lifecycle.State.RESUMED) null else {
        rememberInfiniteTransition(label = "battle idle").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (round == 2) 960 else 1250, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fighter breathing",
        )
    }
    val heroAttacks = turn?.feedback?.correct == true
    val hit = phase == SurvivalPhase.IMPACT
    val color = strikeColor(turn)
    val motion by remember(turn, time, reducedMotion) {
        derivedStateOf { turn?.let { fighterMotion(it, time(), reducedMotion) } ?: stillFighters }
    }
    val flash = if (hit && strongEffects) ColorFilter.tint(color.copy(alpha = .55f), BlendMode.SrcAtop) else null
    val explorerFrame = when {
        phase >= SurvivalPhase.DEFEAT && turn?.victorious == true -> 5
        phase >= SurvivalPhase.IMPACT && turn != null && turn.healthLost > 0 &&
            (phase < SurvivalPhase.DEFEAT || turn.playerDefeated) -> 4
        heroAttacks && phase == SurvivalPhase.WINDUP -> 2
        heroAttacks && phase in SurvivalPhase.CASTING..SurvivalPhase.IMPACT -> 3
        heroAttacks && phase == SurvivalPhase.RECOVERY -> 2
        !heroAttacks && turn?.guarded == true && phase in SurvivalPhase.WINDUP..SurvivalPhase.IMPACT -> 2
        else -> 0
    }
    val enemyFrame = when {
        phase >= SurvivalPhase.DEFEAT && turn?.enemyDefeated == true -> 5
        phase == SurvivalPhase.ENRAGE -> 3
        bossEntering -> 3
        heroAttacks && phase in SurvivalPhase.IMPACT..SurvivalPhase.RECOVERY -> 4
        !heroAttacks && phase == SurvivalPhase.WINDUP -> if (boss) 2 else 1
        !heroAttacks && phase in SurvivalPhase.STRIKE..SurvivalPhase.IMPACT -> when {
            turn?.strike == SurvivalStrike.WARD -> 1
            boss || turn?.strike == SurvivalStrike.LEAF -> 3
            else -> 2
        }
        intent == SurvivalIntent.WARD && phase == SurvivalPhase.READY -> 1
        round == 2 && phase == SurvivalPhase.READY -> 3
        else -> 0
    }

    BoxWithConstraints(modifier.clipToBounds()) {
        val width = maxWidth
        val enemyMovement = when (turn?.strike) {
            SurvivalStrike.CHARGE -> width * if (round == 2) .36f else .31f
            SurvivalStrike.WARD -> 0.dp
            SurvivalStrike.LEAF -> width * .07f
            else -> width * .045f
        }
        val knockback = when (round) {
            3 -> 7.dp
            2 -> 14.dp
            else -> 28.dp
        }
        val stagger = when (round) {
            3 -> 3.5f
            2 -> 8f
            else -> 13f
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = (if (boss) 9.dp else 6.dp).toPx() * impactShake(turn, time(), strongEffects) }) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0x4D405748), Color(0x2915251F))),
            ))
            FighterShadow(Modifier.align(Alignment.BottomStart).padding(start = 15.dp, bottom = 6.dp), width * .38f) { 1f - motion.heroDown }
            FighterShadow(Modifier.align(Alignment.BottomEnd).padding(end = 11.dp, bottom = 6.dp), width * .41f) { arrival() * (1f - motion.enemyDown) }
            if (enraged && turn?.enemyDefeated != true) {
                Box(Modifier.fillMaxSize().drawWithCache {
                    val center = Offset(size.width * .76f, size.height * .58f)
                    val radius = size.height * .41f
                    val aura = Brush.radialGradient(listOf(combatViolet, Color.Transparent), center, radius)
                    val outline = Stroke(3.dp.toPx())
                    onDrawBehind {
                        val pulse = if (phase == SurvivalPhase.ENRAGE && !reducedMotion && turn != null) {
                            sin(PI.toFloat() * segment(time(), turn.settleMs.toFloat(), turn.durationMs.toFloat()))
                        } else 0f
                        val growth = 1f + .15f / .41f * pulse
                        scale(growth, pivot = center) {
                            drawCircle(aura, radius, center, alpha = .38f + .42f * pulse)
                        }
                        if (strongEffects && pulse > 0f) {
                            drawCircle(combatViolet.copy(alpha = .55f * pulse), radius * growth, center, style = outline)
                        }
                    }
                })
            }
            SurvivalSprite(
                SurvivalFighter.EXPLORER, art.explorer, explorerFrame,
                Modifier.align(Alignment.BottomStart).padding(bottom = 6.dp).width(width * .47f).fillMaxHeight()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        transformOrigin = TransformOrigin(.50f, .98f)
                        val (swing, windup, recoil, heroDown) = motion
                        val knocked = if ((turn?.healthLost ?: 0) > 0) recoil else 0f
                        translationX = if (heroAttacks) width.toPx() * (.075f * swing - .026f * windup) else -19.dp.toPx() * knocked
                        translationY = if (reducedMotion) 0f else (32.dp.toPx() * heroDown - 19.dp.toPx() * motion.victoryLift)
                        val extension = if (turn?.strike == SurvivalStrike.FIRE) 13f else 8f
                        val attackTilt = if (heroAttacks) extension * swing - 9f * windup else 0f
                        rotationZ = if (reducedMotion) 0f else attackTilt - 9f * knocked - 39f * heroDown
                        scaleY = 1f - .07f * windup - .12f * knocked
                        alpha = 1f - .62f * heroDown
                    }.testTag("survival_explorer"),
                colorFilter = flash?.takeIf { (turn?.healthLost ?: 0) > 0 },
                breath = idle,
            )
            SurvivalSprite(
                if (boss) SurvivalFighter.DRAGON else SurvivalFighter.MOSS,
                if (boss) art.dragon else art.moss,
                enemyFrame,
                Modifier.align(Alignment.BottomEnd).padding(bottom = 6.dp).width(width * if (boss) .61f else .49f)
                    .fillMaxHeight(if (boss) 1f else .91f)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        transformOrigin = TransformOrigin(.50f, .98f)
                        val (swing, windup, recoil, _, enemyDown) = motion
                        val entered = arrival()
                        val enter = if (reducedMotion) 0f else 44.dp.toPx() * (1f - entered)
                        val force = if (turn?.heavyImpact == true) 1.28f else 1f
                        translationX = enter + if (heroAttacks) knockback.toPx() * recoil * force
                            else -enemyMovement.toPx() * swing + 10.dp.toPx() * windup
                        val lift = if (round == 1 && heroAttacks) 8.dp.toPx() * recoil else 0f
                        val descent = if (bossEntering) -24.dp.toPx() * (1f - entered) else 0f
                        translationY = if (reducedMotion) 0f else descent + (if (boss) 26.dp else 8.dp).toPx() * enemyDown - lift
                        val tilt = if (heroAttacks) stagger * recoil * force else -12f * swing + 8f * windup
                        rotationZ = if (reducedMotion) 0f else tilt + (if (boss) 11f * enemyDown else 0f)
                        scaleX = if (round == 2) 1.06f else 1f
                        val squeeze = if (heroAttacks) recoil else .65f * windup
                        val squash = if (!heroAttacks) .17f else if (boss) .04f else if (round == 2) .08f else .15f
                        scaleY = 1f - squash * squeeze
                        alpha = entered * (1f - (if (boss) 1f else .84f) * enemyDown)
                    }.testTag("survival_enemy"),
                colorFilter = flash?.takeIf { heroAttacks },
                breath = idle,
            )
            if (shielded) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width * .23f, size.height * .60f)
                    val radius = size.height * .28f
                    drawCircle(combatIce.copy(alpha = .13f), radius, center)
                    drawCircle(combatIce.copy(alpha = .82f), radius, center, style = Stroke(2.dp.toPx()))
                }
            }
            if (intent == SurvivalIntent.WARD && (phase == SurvivalPhase.READY || phase == SurvivalPhase.WINDUP)) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = size.enemyContact(round)
                    val radius = size.height * if (boss) .31f else .22f
                    drawCircle(combatMint.copy(alpha = .10f), radius, center)
                    drawArc(combatMint.copy(alpha = .67f), 105f, 152f, false,
                        center - Offset(radius, radius), Size(radius * 2f, radius * 2f), style = Stroke(3.dp.toPx()))
                }
            }
            if (strongEffects && bossEntering) {
                BossSceneLeaves(Modifier.fillMaxSize(), combatGold, arrival)
            }
            if (strongEffects && phase == SurvivalPhase.ENRAGE && turn != null) {
                BossSceneLeaves(Modifier.fillMaxSize(), combatViolet) {
                    segment(time(), turn.settleMs.toFloat(), turn.durationMs.toFloat())
                }
            }
            if (turn != null && !reducedMotion) {
                if (phase <= SurvivalPhase.RECOVERY) StrikeEffects(Modifier.fillMaxSize(), turn, time, color, art.explorer)
                if (turn.strike == SurvivalStrike.SPELL && phase == SurvivalPhase.STRIKE) {
                    LetterBurst(turn, time, color)
                }
                if (turn.enemyDefeated && phase >= SurvivalPhase.DEFEAT) {
                    DefeatParticles(Modifier.fillMaxSize(), turn, time, if (boss) combatViolet else combatMint)
                }
            }
            if (turn != null && phase >= SurvivalPhase.IMPACT && phase != SurvivalPhase.COMPLETE) {
                val targetIsEnemy = heroAttacks || turn.strike == SurvivalStrike.WARD
                val contact = when {
                    turn.feedback.shieldBroken -> "Phá khiên · −${turn.damage} HP"
                    heroAttacks && turn.damage > turn.before.baseDamage -> "Đòn mạnh · −${turn.damage} HP"
                    heroAttacks -> "−${turn.damage} HP"
                    turn.guarded -> "Chặn đòn"
                    turn.feedback.relaxedSave -> "Giữ 1 tim"
                    turn.strike == SurvivalStrike.WARD -> "Dựng khiên"
                    turn.feedback.energyLost > 0 -> "−${turn.healthLost} tim · −${turn.feedback.energyLost} NL"
                    else -> "−${turn.healthLost} tim"
                }
                FloatingCombatText(
                    contact, Modifier.align(if (targetIsEnemy) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 25.dp).clearAndSetSemantics {},
                    turn, time, color, reducedMotion,
                )
                val milestone = when {
                    turn.feedback.comboShield -> "Combo ×5 · Khiên"
                    turn.comboMilestone && turn.after.streak == 3 -> "Combo ×3 · +50 XP"
                    turn.comboMilestone -> "Combo ×${turn.after.streak}"
                    else -> null
                }
                val rewards = listOfNotNull(
                    milestone,
                    "+${turn.energyGained} NL".takeIf { turn.energyGained > 0 },
                    "+${turn.healing} tim".takeIf { turn.healing > 0 },
                    "Dựng khiên".takeIf { turn.feedback.shieldRaised && !turn.feedback.comboShield },
                )
                if (phase < SurvivalPhase.ENRAGE && rewards.isNotEmpty()) {
                    FloatingCombatText(
                        rewards.joinToString(" · "),
                        Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp),
                        turn, time, if (turn.comboMilestone) combatGold else combatIce, reducedMotion, compact = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingCombatText(
    text: String,
    modifier: Modifier,
    turn: SurvivalTurn,
    clock: () -> Float,
    color: Color,
    reducedMotion: Boolean,
    compact: Boolean = false,
) {
    val style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleLarge
    Text(
        text,
        modifier.graphicsLayer {
            if (!reducedMotion) {
                val elapsed = clock()
                translationY = -(if (compact) 18.dp else 29.dp).toPx() * segment(elapsed, turn.impactMs.toFloat(), turn.impactMs + 450f)
                alpha = 1f - segment(elapsed, turn.recoverMs + 50f, turn.impactMs + 430f)
            }
        }.background(Color(0xDC15251E), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 4.dp),
        color = color,
        style = style,
    )
}

@Composable
private fun FighterShadow(modifier: Modifier, width: Dp, opacity: () -> Float) {
    Box(modifier.width(width).height(10.dp).graphicsLayer { alpha = opacity() }.background(Color(0x8209130E), CircleShape))
}

@Composable
private fun DefeatParticles(modifier: Modifier, turn: SurvivalTurn, clock: () -> Float, color: Color) {
    Canvas(modifier) {
        val progress = segment(clock(), turn.settleMs.toFloat(), turn.durationMs.toFloat())
        val center = size.enemyContact(turn.before.round)
        if (turn.victorious) {
            val reach = (19.dp.toPx() + 90.dp.toPx() * progress)
            drawCircle(combatGold.copy(alpha = (1f - progress) * .73f), reach, center, style = Stroke(2.dp.toPx()))
        }
        repeat(if (turn.victorious) 16 else 8) { index ->
            val angle = index * 2.4f
            val direction = Offset(cos(angle), sin(angle) - .7f)
            val distance = (18 + index % 4 * 10).dp.toPx() * progress
            drawCircle(color.copy(alpha = (1f - progress) * .82f), (3 + index % 2).dp.toPx(), center + direction * distance)
        }
    }
}

private data class FighterMotion(
    val swing: Float = 0f,
    val windup: Float = 0f,
    val recoil: Float = 0f,
    val heroDown: Float = 0f,
    val enemyDown: Float = 0f,
    val victoryLift: Float = 0f,
)

private val stillFighters = FighterMotion()

private fun fighterMotion(turn: SurvivalTurn, time: Float, reduced: Boolean): FighterMotion {
    val collapse = segment(time, turn.settleMs.toFloat(), turn.durationMs.toFloat())
    val start = if (turn.feedback.correct) turn.castMs else turn.releaseMs
    val arrived = if (turn.feedback.correct) turn.releaseMs else turn.impactMs.toFloat()
    val release = if (reduced) 0f else segment(time, start, arrived)
    val returnToIdle = if (reduced) 1f else segment(time, turn.recoverMs.toFloat(), turn.settleMs.toFloat())
    return FighterMotion(
        swing = minOf(release, 1f - returnToIdle),
        windup = if (reduced) 0f else segment(time, 0f, start) * (1f - release),
        recoil = if (!reduced && time >= turn.impactMs) 1f - returnToIdle else 0f,
        heroDown = if (turn.playerDefeated) collapse else 0f,
        enemyDown = if (turn.enemyDefeated) collapse else 0f,
        victoryLift = if (turn.victorious && !reduced) sin(PI.toFloat() * collapse) else 0f,
    )
}

internal fun strikeColor(turn: SurvivalTurn?): Color = when {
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

private fun Size.heroBook(art: ImageBitmap, inset: Float, casting: Boolean): Offset {
    val ratio = (art.width / 3f) / SurvivalFighter.EXPLORER.frameHeight
    val region = width * .47f
    val drawn = minOf(region, (height - inset).coerceAtLeast(0f) * ratio)
    val left = (region - drawn) / 2f
    val baseline = height - inset
    return if (casting) Offset(left + .48f * drawn, baseline - .63f * drawn / ratio)
    else Offset(left + .64f * drawn, baseline - .57f * drawn / ratio)
}
private fun Size.heroRelease() = Offset(width * .48f, height * .48f)
private fun Size.enemyContact(round: Int) = Offset(width * if (round == 3) .64f else .74f, height * .60f)

private val impactRays = List(9) { index ->
    val angle = index * 2.0 * PI / 9.0
    Offset(cos(angle).toFloat(), sin(angle).toFloat())
}

@Composable
private fun StrikeEffects(modifier: Modifier, turn: SurvivalTurn, clock: () -> Float, color: Color, explorer: ImageBitmap) {
    val effectPath = remember { Path() }
    Canvas(modifier) {
        val time = clock()
        val hero = turn.feedback.correct
        val start = if (hero) size.heroRelease() else size.enemyContact(turn.before.round)
        val ward = turn.strike == SurvivalStrike.WARD
        val target = if (hero || ward) size.enemyContact(turn.before.round) else Offset(size.width * .25f, size.height * .60f)
        if (time < turn.releaseMs) {
            val charge = segment(time, 0f, turn.releaseMs)
            val cast = if (hero) segment(time, turn.castMs, turn.releaseMs) else 1f
            val book = size.heroBook(explorer, 6.dp.toPx(), casting = cast > 0f)
            val focus = if (hero) book + (start - book) * cast else start
            val radius = (if (hero) 17.dp else 23.dp).toPx() * (1f - .45f * charge)
            drawCircle(color.copy(alpha = charge * .25f), radius, focus)
            drawCircle(color.copy(alpha = charge * .80f), radius, focus, style = Stroke(2.dp.toPx()))
            drawCircle(Color(0xFFFFF6DE).copy(alpha = .8f * charge), (2.dp.toPx() + radius * .23f), focus)
            if (turn.strike == SurvivalStrike.RECALL && cast > 0f) {
                drawCircle(color.copy(alpha = .45f * cast), radius * (1f + cast), focus, style = Stroke(1.5.dp.toPx()))
            }
        }
        if (turn.strike == SurvivalStrike.FRENZY && !turn.guarded) {
            drawBossEnergyTether(turn, time, start, target, effectPath)
        } else if (!ward && turn.strike != SurvivalStrike.CHARGE && turn.strike != SurvivalStrike.SPELL &&
            time in turn.releaseMs..turn.impactMs.toFloat()
        ) {
            val travel = (time - turn.releaseMs) / turn.strike.travelMs
            drawProjectile(turn.strike, start, target, travel, color, effectPath)
        }
        val fade = 1f - segment(time, turn.impactMs.toFloat(), turn.impactMs + 220f)
        if (time >= turn.impactMs && fade > 0f) {
            val burst = if (turn.heavyImpact) 1.32f else 1f
            val radius = (12.dp.toPx() + 19.dp.toPx() * (1f - fade)) * burst
            drawCircle(color.copy(alpha = fade * .33f), radius, target)
            drawCircle(Color(0xFFFFF8DF).copy(alpha = fade * fade * .9f), 5.dp.toPx() + 6.dp.toPx() * fade, target)
            if (ward || turn.guarded || turn.feedback.relaxedSave || turn.feedback.enemyShield) {
                drawCircle(color.copy(alpha = fade), radius + 5.dp.toPx(), target, style = Stroke(2.dp.toPx()))
                return@Canvas
            }
            if (turn.feedback.shieldBroken) {
                val arcRadius = radius * 1.75f
                val bounds = Size(arcRadius * 2f, arcRadius * 2f)
                val edge = target - Offset(arcRadius, arcRadius)
                repeat(4) { shard ->
                    drawArc(combatMint.copy(alpha = fade), shard * 90f + 15f, 48f, false, edge, bounds,
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            if (turn.heavyImpact) {
                drawCircle(color.copy(alpha = fade * .52f), radius * 1.22f, target, style = Stroke(2.dp.toPx()))
            }
            impactRays.forEachIndexed { index, dir ->
                val length = (if (index % 2 == 0) 15.dp else 8.dp).toPx() * burst
                drawLine(color.copy(alpha = fade), target + dir * radius, target + dir * (radius + length), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun LetterBurst(turn: SurvivalTurn, clock: () -> Float, color: Color) {
    val word = turn.castWord ?: turn.feedback.answer
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val letters = remember(word, measurer, style) {
        survivalGlyphs(word.uppercase()).map { measurer.measure(it, style = style, maxLines = 1) }
    }
    val widest = remember(letters) { letters.maxOfOrNull { it.size.width } ?: 0 }
    val shadow = remember { Shadow(Color(0xFF151322), Offset(1f, 2f), 6f) }
    Canvas(Modifier.fillMaxSize().testTag("survival_letter_burst")) {
        val travel = ((clock() - turn.releaseMs) / turn.strike.travelMs).coerceIn(0f, 1f)
        val spread = sin(PI.toFloat() * travel).coerceAtLeast(0f)
        val start = size.heroRelease()
        val center = start + (size.enemyContact(turn.before.round) - start) * travel
        drawCircle(color.copy(alpha = .55f), (5.dp.toPx() + 3.dp.toPx() * spread), center)
        val room = 2f * minOf(center.x, size.width - center.x) - widest
        val spacing = (maxOf(13.dp.toPx(), widest + 2.dp.toPx()) * spread)
            .coerceAtMost(room.coerceAtLeast(0f) / letters.lastIndex.coerceAtLeast(1))
        val alpha = (spread * 2f).coerceAtMost(1f)
        letters.forEachIndexed { index, glyph ->
            val x = (index - letters.lastIndex / 2f) * spacing
            val y = (-13.dp.toPx() + sin(index * 1.7f) * 8.dp.toPx()) * spread
            val topLeft = center + Offset(x - glyph.size.width / 2f, y - glyph.size.height / 2f)
            drawText(glyph, color, topLeft = topLeft, alpha = alpha, shadow = shadow)
        }
    }
}

private fun DrawScope.drawProjectile(
    strike: SurvivalStrike,
    start: Offset,
    target: Offset,
    travel: Float,
    color: Color,
    outline: Path,
) {
    val path = target - start
    val tip = start + path * travel
    val tail = start + path * (travel - .28f).coerceAtLeast(0f)
    val bend = sin(PI.toFloat() * travel)
    val thickness = 2.dp.toPx()
    outline.rewind()
    when (strike) {
        SurvivalStrike.GLYPH -> {
            with(outline) {
                moveTo(tail.x, tail.y + 16.dp.toPx())
                quadraticTo(tip.x + 12.dp.toPx(), tip.y + 10.dp.toPx(), tip.x, tip.y - 16.dp.toPx())
                quadraticTo(tip.x - 9.dp.toPx(), tip.y + 3.dp.toPx(), tail.x, tail.y + 16.dp.toPx())
                close()
            }
            drawPath(outline, color)
        }
        SurvivalStrike.FIRE -> {
            val ember = Color(0xFFFF7846)
            with(outline) {
                moveTo(tail.x, tail.y + 5.dp.toPx())
                quadraticTo(tip.x - 23.dp.toPx(), tip.y - 26.dp.toPx(), tip.x + 9.dp.toPx(), tip.y)
                quadraticTo(tip.x - 6.dp.toPx(), tip.y + 21.dp.toPx(), tail.x, tail.y + 5.dp.toPx())
                close()
            }
            drawPath(outline, ember.copy(alpha = .76f))
            drawLine(color, tail + path * .07f, tip, 8.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFFFEDB7), 5.dp.toPx(), tip)
        }
        SurvivalStrike.TRANSLATE -> {
            val rise = Offset(0f, 16.dp.toPx() * bend)
            with(outline) {
                moveTo(tail.x, tail.y)
                quadraticTo(tip.x - 12.dp.toPx(), tip.y - 2f * rise.y, tip.x, tip.y - rise.y)
            }
            drawPath(outline, color, style = Stroke(2f * thickness, cap = StrokeCap.Round))
        }
        SurvivalStrike.GAP -> {
            drawLine(color.copy(alpha = .26f), tail, tip, 4f * thickness, StrokeCap.Round)
            drawLine(color, tail, tip, thickness, StrokeCap.Round)
            drawCircle(Color(0xFFF4FFDF), 3.dp.toPx(), tip)
            drawCircle(color, 6.dp.toPx(), tip, style = Stroke(thickness))
        }
        SurvivalStrike.SYNONYM -> {
            val separation = 16.dp.toPx() * bend
            val upper = tip - Offset(0f, separation)
            val lower = tip + Offset(0f, separation)
            val mint = combatIce
            drawLine(mint.copy(alpha = .65f), tail, upper, thickness, StrokeCap.Round)
            drawLine(color.copy(alpha = .65f), tail, lower, thickness, StrokeCap.Round)
            drawCircle(mint, 4.dp.toPx(), upper)
            drawCircle(color, 4.dp.toPx(), lower)
            if (travel > .72f) drawCircle(color, 8.dp.toPx() * travel, tip, style = Stroke(thickness))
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
        SurvivalStrike.LEAF -> {
            val lift = Offset(0f, -26.dp.toPx() * bend)
            val point = tip + lift
            val radius = 10.dp.toPx()
            with(outline) {
                moveTo(point.x - radius, point.y + radius * .4f)
                quadraticTo(point.x - radius, point.y - radius, point.x + radius, point.y - radius * .5f)
                quadraticTo(point.x + radius * .6f, point.y + radius, point.x - radius, point.y + radius * .4f)
                close()
            }
            drawLine(color.copy(alpha = .36f), tail, point, thickness, StrokeCap.Round)
            drawPath(outline, color)
            drawLine(Color(0xFF436130), point - Offset(radius * .75f, -radius * .25f), point + Offset(radius * .65f, -radius * .3f), thickness)
        }
        else -> {
            val width = if (strike == SurvivalStrike.BREATH || strike == SurvivalStrike.FRENZY) 14.dp.toPx() else 6.dp.toPx()
            drawLine(color.copy(alpha = .44f), tail, tip, width, StrokeCap.Round)
            with(outline) {
                moveTo(tip.x, tip.y - 7.dp.toPx())
                lineTo(tip.x + 12.dp.toPx(), tip.y)
                lineTo(tip.x, tip.y + 7.dp.toPx())
                lineTo(tip.x - 12.dp.toPx(), tip.y)
                close()
            }
            drawPath(outline, color)
        }
    }
}

internal fun segment(time: Float, from: Float, to: Float) =
    FastOutSlowInEasing.transform(((time - from) / (to - from)).coerceIn(0f, 1f))

private fun impactShake(turn: SurvivalTurn?, time: Float, enabled: Boolean): Float {
    if (!enabled || turn == null) return 0f
    val offset = time - turn.impactMs
    if (offset !in 0f..106f) return 0f
    return (1f - offset / 106f) * sin(offset / 11f)
}
