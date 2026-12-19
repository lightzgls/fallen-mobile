package com.fallen.presentation.features.survival

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.fallen.R
import com.fallen.domain.model.SurvivalFight
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRun
import com.fallen.presentation.components.AppIcon

internal const val SurvivalTitle = "Sinh tồn từ vựng"

@Composable
internal fun SurvivalTheme(content: @Composable () -> Unit) {
    val window = LocalActivity.current?.window
    val lightBars = MaterialTheme.colorScheme.background.luminance() > .5f
    DisposableEffect(window, lightBars) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = lightBars
            bars?.isAppearanceLightNavigationBars = lightBars
        }
    }
    val colors = MaterialTheme.colorScheme.copy(
        primary = SurvivalBattleColors.Gold,
        onPrimary = SurvivalBattleColors.Ink,
        surface = SurvivalBattleColors.Night,
        onSurface = SurvivalBattleColors.Light,
        onSurfaceVariant = SurvivalBattleColors.Quiet,
        error = Color(0xFFFFA9A9),
        outline = SurvivalBattleColors.Edge,
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides SurvivalBattleColors.Light) {
            content()
        }
    }
}

@Composable
internal fun SurvivalBattlePage(
    scrollState: ScrollState,
    busy: Boolean,
    back: () -> Unit,
    backdrop: (@Composable () -> Unit)? = null,
    combatMode: Boolean = false,
    content: @Composable ColumnScope.(Dp, Dp) -> Unit,
) {
    SurvivalTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(SurvivalBattleColors.Night).safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            backdrop?.invoke()
            val width = minOf(maxWidth, 580.dp)
            val arenaHeight = minOf(width * .64f, maxHeight * .36f).coerceAtLeast(120.dp)
            val compactTitle = combatMode && (maxHeight < 530.dp || LocalDensity.current.fontScale >= 1.3f)
            Column(Modifier.widthIn(max = width).fillMaxWidth()) {
                Box {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SurvivalIconButton(AppIcon.Back, "Quay lại", back)
                        Text(
                            SurvivalTitle,
                            Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.Center,
                            style = if (compactTitle) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.size(48.dp))
                    }
                    if (busy) {
                        LinearProgressIndicator(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                            trackColor = SurvivalBattleColors.Track,
                        )
                    }
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val viewport = (maxHeight - 12.dp).coerceAtLeast(0.dp)
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scrollState).padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { content(arenaHeight, viewport) }
                }
            }
        }
    }
}

@Composable
internal fun SurvivalBattleStage(
    viewport: Dp,
    arenaHeight: Dp,
    allowBoardOverlap: Boolean,
    minimumArenaHeight: Dp = 0.dp,
    status: @Composable () -> Unit,
    arena: @Composable () -> Unit,
    board: @Composable () -> Unit,
) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        val fullWidth = Constraints.fixedWidth(width)
        val height = viewport.roundToPx()
        val gap = 6.dp.roundToPx()
        val dockHeight = if (viewport < 400.dp) {
            viewport * .54f
        } else {
            (viewport * .39f).coerceIn(252.dp, 312.dp)
        }.roundToPx().coerceAtMost(height)
        val controls = subcompose("controls", board).single().measure(fullWidth.copy(minHeight = dockHeight))
        val hud = subcompose("status", status).single().measure(fullWidth)
        val arenaSpace = minOf(arenaHeight.roundToPx(), height - dockHeight - hud.height - gap)
            .coerceAtLeast(minimumArenaHeight.roundToPx())
        val battlefield = if (arenaSpace >= 52.dp.roundToPx()) {
            subcompose("arena", arena).single().measure(Constraints.fixed(width, arenaSpace))
        } else null
        val sceneHeight = hud.height + (battlefield?.height ?: 0) + gap
        val layoutHeight = maxOf(height, controls.height + if (allowBoardOverlap) 0 else sceneHeight)
        val dockTop = layoutHeight - controls.height
        layout(width, layoutHeight) {
            if (dockTop >= hud.height) hud.placeRelative(0, 0)
            if (dockTop > hud.height) battlefield?.placeRelative(0, hud.height)
            controls.placeRelative(0, dockTop)
        }
    }
}

@Composable
internal fun SurvivalBattlePath(run: SurvivalRun) {
    val label = run.positionLabel
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("survival_journey_progress")
            .semantics(mergeDescendants = true) { stateDescription = run.scoreLabel },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, Modifier.background(SurvivalBattleColors.Rune, CutCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            color = SurvivalBattleColors.Light, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        )
        SurvivalPathSegments(run, Modifier.weight(1f))
    }
}

@Composable
private fun SurvivalPathSegments(run: SurvivalRun, modifier: Modifier) {
    Canvas(modifier.height(10.dp)) {
        val gap = minOf(3.dp.toPx(), size.width / 28f)
        val width = (size.width - gap * 14) / 12
        val cycleStart = if (run.mode == SurvivalMode.ENDLESS) (run.encounter.number - 1) / 12 * 12 else 0
        val current = (run.encounter.number - 1 - cycleStart).coerceIn(0, 11)
        repeat(12) { index ->
            val height = (if (index == current) 9.dp else 4.dp).toPx()
            val color = when {
                index == current -> SurvivalBattleColors.Gold
                index < run.wins - cycleStart -> SurvivalBattleColors.Gold.copy(alpha = .65f)
                else -> SurvivalBattleColors.Track
            }
            drawRect(color, Offset(index * (width + gap) + index / 3 * gap, (size.height - height) / 2),
                Size(width, height))
        }
    }
}

@Composable
internal fun SurvivalBattleHud(
    run: SurvivalRun, combat: SurvivalFight?, vitals: State<SurvivalVitals>, artwork: SurvivalArt, enemyName: String,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SurvivalFighterCard(Modifier.weight(1f), "Pháp sư", null, artwork, { vitals.value.heroHp }, run.heroMaxHp, vitals.value.heroShield) {
            val energy = vitals.value.energy
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (energy < run.maxEnergy) {
                    SurvivalPixelMark(SurvivalPixelIcon.Bolt, SurvivalBattleColors.Cyan, Modifier.size(12.dp))
                    Text(
                        "$energy/${run.maxEnergy}",
                        Modifier.semantics { stateDescription = "Năng lượng $energy/${run.maxEnergy}" },
                        color = SurvivalBattleColors.Light, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    )
                }
                SurvivalEnergyTrack(energy, run.maxEnergy, Modifier.weight(1f))
            }
        }
        if (combat != null) {
            SurvivalFighterCard(Modifier.weight(1f), enemyName, run.encounter.enemy, artwork,
                { vitals.value.enemyHp }, combat.enemyMaxHp, vitals.value.enemyShield) {}
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SurvivalEnergyTrack(energy: Int, capacity: Int, modifier: Modifier) {
    val full = energy == capacity
    val fill = if (full) SurvivalBattleColors.Gold else SurvivalBattleColors.Cyan
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(capacity) { index ->
                Box(
                    Modifier.weight(1f).height(8.dp)
                        .background(if (index < energy) fill else SurvivalBattleColors.Track, CutCornerShape(2.dp)),
                )
            }
        }
        if (full) {
            Text(
                stringResource(R.string.bao_tu_san_sang),
                Modifier.weight(1.7f, fill = false).semantics { stateDescription = "Năng lượng $energy/$capacity" },
                color = fill, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SurvivalFighterCard(
    modifier: Modifier, name: String, enemy: String?, artwork: SurvivalArt,
    hp: () -> Double, maxHp: Double, shield: Double,
    extra: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val showPortrait = LocalDensity.current.fontScale < 1.3f
    Column(
        modifier.fillMaxHeight().heightIn(min = 72.dp).border(1.dp, SurvivalBattleColors.Edge, shape)
            .background(Brush.verticalGradient(listOf(SurvivalBattleColors.Sky.copy(alpha = .46f), SurvivalBattleColors.Night)), shape)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showPortrait) {
                val portraitShape = CutCornerShape(5.dp)
                Box(
                    Modifier.size(39.dp).clip(portraitShape).background(SurvivalBattleColors.Track)
                        .border(1.dp, SurvivalBattleColors.Frame, portraitShape),
                    contentAlignment = Alignment.Center,
                ) { SurvivalPortrait(artwork, enemy, Modifier.fillMaxSize().padding(2.dp)) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        name, Modifier.weight(1f), color = SurvivalBattleColors.Quiet, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (shield > 0) {
                        val amount = survivalPoints(shield)
                        val label = if (enemy == null) "Khiên $amount" else "Khiên quái $amount"
                        Row(
                            Modifier.semantics(mergeDescendants = true) { contentDescription = label },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SurvivalPixelMark(SurvivalPixelIcon.Shield, SurvivalBattleColors.Cyan, Modifier.size(9.dp))
                            Text(amount, color = SurvivalBattleColors.Cyan, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                SurvivalHealthReadout(if (enemy == null) "survival_hero_hp" else "survival_enemy_hp", hp, maxHp)
            }
        }
        extra()
    }
}

@Composable
internal fun SurvivalHealthReadout(tag: String, hp: () -> Double, maxHp: Double) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        SurvivalPixelMark(SurvivalPixelIcon.Heart, SurvivalBattleColors.Heart, Modifier.size(12.dp))
        Text(
            "${survivalPoints(hp())}/${survivalPoints(maxHp)} HP",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        )
    }
    val progress = { if (maxHp > 0) (hp() / maxHp).coerceIn(0.0, 1.0).toFloat() else 0f }
    Canvas(
        Modifier.fillMaxWidth().height(7.dp).testTag(tag)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f) },
    ) {
        val width = size.width * progress()
        drawRect(SurvivalBattleColors.Track)
        if (width > 0f) {
            drawRect(SurvivalBattleColors.Heart, size = Size(width, size.height))
            drawRect(SurvivalBattleColors.Light.copy(alpha = .32f), size = Size(width, 1.dp.toPx()))
        }
    }
}

internal enum class SurvivalEnemyIntent(val label: String, val icon: SurvivalPixelIcon, val rim: Color, val fill: Color) {
    ATTACK("Tấn công", SurvivalPixelIcon.Blades, Color(0xFFFFAA8C), Color(0xFF8B3038)),
    CHARGE("Tích lực", SurvivalPixelIcon.Flame, SurvivalBattleColors.Gold, Color(0xFF62402C)),
    SHIELD("Dựng khiên", SurvivalPixelIcon.Shield, SurvivalBattleColors.Cyan, Color(0xFF245367)),
    DRAIN("Hút năng lượng", SurvivalPixelIcon.DrainCrystal, Color(0xFFE0B6FF), Color(0xFF503663)),
    REST("Nghỉ nhịp", SurvivalPixelIcon.Heart, Color(0xFFBDE8A3), Color(0xFF2D5938)),
}

@Composable
internal fun SurvivalIntentMarker(intent: SurvivalEnemyIntent, modifier: Modifier = Modifier) {
    val ink = if (intent == SurvivalEnemyIntent.CHARGE || intent == SurvivalEnemyIntent.DRAIN) intent.rim else SurvivalBattleColors.Light
    SurvivalBattleMarker(intent.icon, intent.fill, intent.rim, ink, modifier)
}

@Composable
internal fun SurvivalBattleMarker(icon: SurvivalPixelIcon, fill: Color, rim: Color, ink: Color, modifier: Modifier) {
    val shape = CutCornerShape(10.dp)
    Box(
        modifier.size(39.dp).background(fill, shape).border(2.dp, rim, shape)
            .padding(4.dp).border(1.dp, rim.copy(alpha = .45f), CutCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) { SurvivalPixelMark(icon, ink, Modifier.size(20.dp)) }
}
