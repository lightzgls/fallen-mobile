package com.fallen.presentation.features.survival

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.SurvivalMotion
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalFight
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalAction

internal const val SurvivalTitle = "Sinh tồn từ vựng"

internal object SurvivalBattleColors {
    val Night = Color(0xFF142033)
    val Sky = Color(0xFF233D59)
    val Light = Color(0xFFFFE9D2)
    val Quiet = Color(0xFFCCD4E4)
    val Edge = Color(0xFFA592A7)
    val Track = Color(0xFF45415C)
    val Frame = Color(0xFF64546F)
    val Rune = Color(0xFF403A56)
    val Gold = Color(0xFFFFCF79)
    val Heart = Color(0xFFFF6265)
    val Cyan = Color(0xFF6BE8F7)
    val Paper = Color(0xFFFFEAD6)
    val PaperInset = Color(0xFFEBD6CA)
    val Ink = Color(0xFF151F34)
}

internal enum class SurvivalPixelIcon(val cells: List<String>) {
    Blades(listOf(
        "###.....###", "####...####", ".####.####.", "..#######..", "...#####...", ".#..###..#.",
        "..#######..", "...##.##...", "..###.###..", ".###...###.", ".#.......#.",
    )),
    Shield(listOf(
        "...#####...", ".#########.", ".##..#..##.", ".##..#..##.", ".#########.", "..#..#..#..",
        "..#..#..#..", "...#####...", "....###....", ".....#.....",
    )),
    Heart(listOf(
        ".###.###.", "#########", "#########", "#########", ".#######.", "..#####..", "...###...", "....#....",
    )),
    Bolt(listOf(
        "....####.", "...####..", "..####...", ".####....", "#######..", "...###...",
        "..###....", "..##.....", ".##......", ".#.......",
    )),
    Speaker(listOf(
        ".....#.......", "....##....#..", "...###..#..#.", "######...#..#", "######...#..#",
        "######...#..#", "...###..#..#.", "....##....#..", ".....#.......",
    )),
    Flame(listOf(
        ".....#.....", ".....##....", "....###....", "....####...", "..#.####...",
        "..######.#.", ".#########.", ".###..####.", ".##....###.", "..##..###..", "...#####...",
    )),
    DrainCrystal(listOf(
        ".......#.......", "......###......", ".#...##.##...#.", "..#..#...#..#..", "####.#.#.#.####",
        "..#..#...#..#..", ".#...##.##...#.", "......###......", ".......#.......",
    )),
    Ticket(listOf(
        "..#######..", ".#########.", "##.......##", "#..#...#..#", ".##.....##.",
        "#..#...#..#", "##.......##", ".#########.", "..#######..",
    )),
    Check(listOf(
        ".........##", "........###", ".......###.", "......###..", "##...###...",
        "###.###....", ".#####.....", "..###......", "...#.......",
    )),
    Cross(listOf(
        "##.....##", "###...###", ".###.###.", "..#####..", "...###...",
        "..#####..", ".###.###.", "###...###", "##.....##",
    )),
    Laurel(listOf(
        "......#......", ".....###.....", "..#..###..#..", ".##.#####.##.", "...#######...",
        "##...###...##", ".##...#...##.", "..##..#..##..", "...#######...", ".....###.....",
    )),
    Restart(listOf(
        ".....###...", ".#..##.##..", ".#.##...##.", ".###.....##", ".#####...##",
        ".........##", ".........##", "##......##.", ".##....##..", "..######...",
    )),
    Infinity(listOf(
        ".......#.......", "...#..###......", ".......#...#...", "..###.....###..",
        ".##.##...##.##.", "##...##.##...##", "##....###....##", "##...##.##...##",
        ".##.##...##.##.", "..###.....###..", "...#...#.......", "......###......", ".......#.......",
    )),
    TrailMap(listOf(
        "...............", "....#.....##...", "..####...#####.", "#######.#######",
        "######.######.#", "#####.###..####", "#..##.#..######", "##.##..########",
        "#.###.#########", "#####.#########", "#######.#######", "######...######",
        "####.......####", "..#.........#..", "...............",
    )),
    Chevron(listOf(
        "##.....", ".##....", "..##...", "...##..", "....##.", ".....##", "....##.",
        "...##..", "..##...", ".##....", "##.....",
    )),
    Book(listOf(
        ".#####.#####.", "##...###...##", "#.....#.....#", "#.###.#.###.#",
        "#.....#.....#", "#.###.#.###.#", "#.....#.....#", "#.....#.....#",
        "######.######", "......#......",
    )),
    BookPlus(listOf(
        ".#####.#####.", "##...###...##", "#.....#.....#", "#.....#.....#",
        "#.....#.....#", "#.....#.....#", "######.######", "......#......",
        "..........#..", "........#####", "..........#..",
    )),
}

internal fun Modifier.survivalRewardFrame(accent: Color): Modifier {
    val outer = CutCornerShape(18.dp)
    val inner = CutCornerShape(14.dp)
    return background(SurvivalBattleColors.Frame, outer).border(1.dp, accent, outer).padding(5.dp)
        .background(Brush.verticalGradient(listOf(Color(0xFF34304D), SurvivalBattleColors.Night)), inner)
        .border(1.dp, accent.copy(alpha = .36f), inner)
}

@Composable
internal fun SurvivalPixelMark(icon: SurvivalPixelIcon, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val pixels = maxOf(icon.cells.size, icon.cells.first().length)
        val unit = size.minDimension / pixels
        val left = (size.width - icon.cells.first().length * unit) / 2
        val top = (size.height - icon.cells.size * unit) / 2
        icon.cells.forEachIndexed { y, row ->
            row.forEachIndexed { x, cell ->
                if (cell == '#') {
                    drawRect(color, Offset(left + x * unit, top + y * unit), Size(unit + .25f, unit + .25f))
                }
            }
        }
    }
}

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
internal fun SurvivalIconButton(
    icon: AppIcon, label: String, click: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(13.dp)
    Surface(
        onClick = click, enabled = enabled, modifier = modifier.size(48.dp).border(1.dp, SurvivalBattleColors.Edge, shape),
        shape = shape, color = SurvivalBattleColors.Night, contentColor = SurvivalBattleColors.Light,
    ) {
        Box(contentAlignment = Alignment.Center) { FallenIcon(icon, description = label) }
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

@Composable
internal fun SurvivalCommandBoard(
    bottomAligned: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme.copy(
        primary = SurvivalBattleColors.Rune,
        onPrimary = SurvivalBattleColors.Light,
        primaryContainer = SurvivalBattleColors.PaperInset,
        onPrimaryContainer = SurvivalBattleColors.Ink,
        secondaryContainer = SurvivalBattleColors.PaperInset,
        onSecondaryContainer = SurvivalBattleColors.Ink,
        surface = SurvivalBattleColors.Paper,
        onSurface = SurvivalBattleColors.Ink,
        onSurfaceVariant = SurvivalBattleColors.Rune,
        surfaceContainerLow = SurvivalBattleColors.Paper,
        surfaceContainerHigh = SurvivalBattleColors.PaperInset,
        surfaceVariant = SurvivalBattleColors.PaperInset,
        outline = SurvivalBattleColors.Frame,
        outlineVariant = SurvivalBattleColors.Edge,
    )
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalContentColor provides SurvivalBattleColors.Ink) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("survival_command_board")
                    .background(SurvivalBattleColors.Rune, CommandPanelRim)
                    .border(1.dp, SurvivalBattleColors.Light, CommandPanelRim)
                    .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 6.dp)
                    .background(Brush.verticalGradient(listOf(SurvivalBattleColors.Paper, SurvivalBattleColors.PaperInset)), SurvivalKeyRim)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, if (bottomAligned) Alignment.Bottom else Alignment.CenterVertically),
                content = content,
            )
        }
    }
}

private val CommandPanelRim = SteppedCorners(4.dp)
internal val SurvivalKeyRim: Shape = SteppedCorners(3.dp)
internal val SurvivalKeyFace: Shape = SteppedCorners(2.dp)

internal data class SurvivalKeyColors(val rim: Color, val face: Color, val highlight: Color, val ink: Color)

internal val SurvivalAttackKeyColors = SurvivalKeyColors(Color(0xFF69402F), Color(0xFFF0B767), Color(0xFFFFDC9A), Color(0xFF352116))
internal val SurvivalCorrectKeyColors = SurvivalKeyColors(Color(0xFF72532E), Color(0xFFFFE1A4), Color(0xFFFFF1C9), Color(0xFF442F19))
private val GuardKeyColors = SurvivalKeyColors(Color(0xFF253046), Color(0xFF465971), Color(0xFF8FA4B9), SurvivalBattleColors.Light)
internal val SurvivalDisabledKeyColors = SurvivalKeyColors(Color(0xFF807581), Color(0xFFD0C5C0), Color(0xFFE7DBD3), Color(0xFF514653))
internal val SurvivalAction.commandColors get() = if (this == SurvivalAction.ATTACK) SurvivalAttackKeyColors else GuardKeyColors
internal val SurvivalAction.commandIcon get() = if (this == SurvivalAction.ATTACK) SurvivalPixelIcon.Blades else SurvivalPixelIcon.Shield

@Composable
internal fun SurvivalCommandKey(
    action: SurvivalAction,
    modifier: Modifier,
    enabled: Boolean,
    prominent: Boolean,
    onClick: () -> Unit,
) {
    val colors = if (enabled) action.commandColors else SurvivalDisabledKeyColors
    val icon = action.commandIcon
    val label: @Composable () -> Unit = {
        Text(action.label, color = colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
    }
    SurvivalPixelKey(
        modifier, colors, enabled, minHeight = if (prominent) 112.dp else 56.dp,
        padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        arrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        onClick = onClick,
    ) {
        if (prominent) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SurvivalPixelMark(icon, colors.ink, Modifier.size(30.dp))
                label()
            }
        } else {
            SurvivalPixelMark(icon, colors.ink, Modifier.size(20.dp))
            label()
        }
    }
}

@Composable
internal fun SurvivalPixelKey(
    modifier: Modifier,
    colors: SurvivalKeyColors,
    enabled: Boolean,
    minHeight: Dp,
    padding: PaddingValues,
    arrangement: Arrangement.Horizontal,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val motion = LocalStudyPreferences.current.effectiveSurvivalMotion
    val travel = animateDpAsState(
        targetValue = if (pressed && motion != SurvivalMotion.REDUCED) 2.dp else 0.dp,
        animationSpec = tween(motion.duration(90f)),
        label = "command key press",
    )
    Box(
        modifier.fillMaxWidth().heightIn(min = minHeight).clip(SurvivalKeyRim).background(colors.rim)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 5.dp)
                .offset { IntOffset(0, travel.value.roundToPx()) }
                .background(if (pressed) colors.face.copy(alpha = .88f) else colors.face, SurvivalKeyFace)
                .border(if (focused) 2.dp else 1.dp, colors.highlight, SurvivalKeyFace).padding(padding),
            horizontalArrangement = arrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

private class SteppedCorners(private val step: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val unit = with(density) { step.roundToPx().toFloat() }.coerceAtMost(size.minDimension / 4f)
        val width = size.width
        val height = size.height
        val corner = unit * 2
        return Outline.Generic(Path().apply {
            moveTo(corner, 0f)
            lineTo(width - corner, 0f)
            lineTo(width - corner, unit)
            lineTo(width - unit, unit)
            lineTo(width - unit, corner)
            lineTo(width, corner)
            lineTo(width, height - corner)
            lineTo(width - unit, height - corner)
            lineTo(width - unit, height - unit)
            lineTo(width - corner, height - unit)
            lineTo(width - corner, height)
            lineTo(corner, height)
            lineTo(corner, height - unit)
            lineTo(unit, height - unit)
            lineTo(unit, height - corner)
            lineTo(0f, height - corner)
            lineTo(0f, corner)
            lineTo(unit, corner)
            lineTo(unit, unit)
            lineTo(corner, unit)
            close()
        })
    }
}
