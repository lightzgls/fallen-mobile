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
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4Fight
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4Action

internal const val SurvivalV4Title = "Sinh tồn từ vựng"

internal object V4BattleColors {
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

internal enum class V4PixelIcon(val cells: List<String>) {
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

internal fun Modifier.survivalV4RewardFrame(accent: Color): Modifier {
    val outer = CutCornerShape(18.dp)
    val inner = CutCornerShape(14.dp)
    return background(V4BattleColors.Frame, outer).border(1.dp, accent, outer).padding(5.dp)
        .background(Brush.verticalGradient(listOf(Color(0xFF34304D), V4BattleColors.Night)), inner)
        .border(1.dp, accent.copy(alpha = .36f), inner)
}

@Composable
internal fun V4PixelMark(icon: V4PixelIcon, color: Color, modifier: Modifier) {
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
internal fun SurvivalV4Theme(content: @Composable () -> Unit) {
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
        primary = V4BattleColors.Gold,
        onPrimary = V4BattleColors.Ink,
        surface = V4BattleColors.Night,
        onSurface = V4BattleColors.Light,
        onSurfaceVariant = V4BattleColors.Quiet,
        error = Color(0xFFFFA9A9),
        outline = V4BattleColors.Edge,
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides V4BattleColors.Light) {
            content()
        }
    }
}

@Composable
internal fun SurvivalV4BattlePage(
    scrollState: ScrollState,
    busy: Boolean,
    back: () -> Unit,
    backdrop: (@Composable () -> Unit)? = null,
    combatMode: Boolean = false,
    content: @Composable ColumnScope.(Dp, Dp) -> Unit,
) {
    SurvivalV4Theme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(V4BattleColors.Night).safeDrawingPadding(),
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
                        V4IconButton(AppIcon.Back, "Quay lại", back)
                        Text(
                            SurvivalV4Title,
                            Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.Center,
                            style = if (compactTitle) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.size(48.dp))
                    }
                    if (busy) {
                        LinearProgressIndicator(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                            trackColor = V4BattleColors.Track,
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
internal fun SurvivalV4BattleStage(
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
internal fun V4IconButton(
    icon: AppIcon, label: String, click: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(13.dp)
    Surface(
        onClick = click, enabled = enabled, modifier = modifier.size(48.dp).border(1.dp, V4BattleColors.Edge, shape),
        shape = shape, color = V4BattleColors.Night, contentColor = V4BattleColors.Light,
    ) {
        Box(contentAlignment = Alignment.Center) { FallenIcon(icon, description = label) }
    }
}

@Composable
internal fun SurvivalV4BattlePath(run: V4Run) {
    val label = run.positionLabel
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("v4_journey_progress")
            .semantics(mergeDescendants = true) { stateDescription = run.scoreLabel },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, Modifier.background(V4BattleColors.Rune, CutCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            color = V4BattleColors.Light, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        )
        V4PathSegments(run, Modifier.weight(1f))
    }
}

@Composable
private fun V4PathSegments(run: V4Run, modifier: Modifier) {
    Canvas(modifier.height(10.dp)) {
        val gap = minOf(3.dp.toPx(), size.width / 28f)
        val width = (size.width - gap * 14) / 12
        val cycleStart = if (run.mode == V4Mode.ENDLESS) (run.encounter.number - 1) / 12 * 12 else 0
        val current = (run.encounter.number - 1 - cycleStart).coerceIn(0, 11)
        repeat(12) { index ->
            val height = (if (index == current) 9.dp else 4.dp).toPx()
            val color = when {
                index == current -> V4BattleColors.Gold
                index < run.wins - cycleStart -> V4BattleColors.Gold.copy(alpha = .65f)
                else -> V4BattleColors.Track
            }
            drawRect(color, Offset(index * (width + gap) + index / 3 * gap, (size.height - height) / 2),
                Size(width, height))
        }
    }
}

@Composable
internal fun SurvivalV4BattleHud(
    run: V4Run, combat: V4Fight?, vitals: State<V4Vitals>, artwork: SurvivalV4Art, enemyName: String,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        V4FighterCard(Modifier.weight(1f), "Pháp sư", null, artwork, { vitals.value.heroHp }, run.heroMaxHp, vitals.value.heroShield) {
            val energy = vitals.value.energy
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (energy < run.maxEnergy) {
                    V4PixelMark(V4PixelIcon.Bolt, V4BattleColors.Cyan, Modifier.size(12.dp))
                    Text(
                        "$energy/${run.maxEnergy}",
                        Modifier.semantics { stateDescription = "Năng lượng $energy/${run.maxEnergy}" },
                        color = V4BattleColors.Light, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    )
                }
                V4EnergyTrack(energy, run.maxEnergy, Modifier.weight(1f))
            }
        }
        if (combat != null) {
            V4FighterCard(Modifier.weight(1f), enemyName, run.encounter.enemy, artwork,
                { vitals.value.enemyHp }, combat.enemyMaxHp, vitals.value.enemyShield) {}
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun V4EnergyTrack(energy: Int, capacity: Int, modifier: Modifier) {
    val full = energy == capacity
    val fill = if (full) V4BattleColors.Gold else V4BattleColors.Cyan
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(capacity) { index ->
                Box(
                    Modifier.weight(1f).height(8.dp)
                        .background(if (index < energy) fill else V4BattleColors.Track, CutCornerShape(2.dp)),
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
private fun V4FighterCard(
    modifier: Modifier, name: String, enemy: String?, artwork: SurvivalV4Art,
    hp: () -> Double, maxHp: Double, shield: Double,
    extra: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val showPortrait = LocalDensity.current.fontScale < 1.3f
    Column(
        modifier.fillMaxHeight().heightIn(min = 72.dp).border(1.dp, V4BattleColors.Edge, shape)
            .background(Brush.verticalGradient(listOf(V4BattleColors.Sky.copy(alpha = .46f), V4BattleColors.Night)), shape)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showPortrait) {
                val portraitShape = CutCornerShape(5.dp)
                Box(
                    Modifier.size(39.dp).clip(portraitShape).background(V4BattleColors.Track)
                        .border(1.dp, V4BattleColors.Frame, portraitShape),
                    contentAlignment = Alignment.Center,
                ) { SurvivalV4Portrait(artwork, enemy, Modifier.fillMaxSize().padding(2.dp)) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        name, Modifier.weight(1f), color = V4BattleColors.Quiet, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (shield > 0) {
                        val amount = survivalV4Points(shield)
                        val label = if (enemy == null) "Khiên $amount" else "Khiên quái $amount"
                        Row(
                            Modifier.semantics(mergeDescendants = true) { contentDescription = label },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            V4PixelMark(V4PixelIcon.Shield, V4BattleColors.Cyan, Modifier.size(9.dp))
                            Text(amount, color = V4BattleColors.Cyan, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                V4HealthReadout(if (enemy == null) "v4_hero_hp" else "v4_enemy_hp", hp, maxHp)
            }
        }
        extra()
    }
}

@Composable
internal fun V4HealthReadout(tag: String, hp: () -> Double, maxHp: Double) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        V4PixelMark(V4PixelIcon.Heart, V4BattleColors.Heart, Modifier.size(12.dp))
        Text(
            "${survivalV4Points(hp())}/${survivalV4Points(maxHp)} HP",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        )
    }
    val progress = { if (maxHp > 0) (hp() / maxHp).coerceIn(0.0, 1.0).toFloat() else 0f }
    Canvas(
        Modifier.fillMaxWidth().height(7.dp).testTag(tag)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f) },
    ) {
        val width = size.width * progress()
        drawRect(V4BattleColors.Track)
        if (width > 0f) {
            drawRect(V4BattleColors.Heart, size = Size(width, size.height))
            drawRect(V4BattleColors.Light.copy(alpha = .32f), size = Size(width, 1.dp.toPx()))
        }
    }
}

internal enum class V4EnemyIntent(val label: String, val icon: V4PixelIcon, val rim: Color, val fill: Color) {
    ATTACK("Tấn công", V4PixelIcon.Blades, Color(0xFFFFAA8C), Color(0xFF8B3038)),
    CHARGE("Tích lực", V4PixelIcon.Flame, V4BattleColors.Gold, Color(0xFF62402C)),
    SHIELD("Dựng khiên", V4PixelIcon.Shield, V4BattleColors.Cyan, Color(0xFF245367)),
    DRAIN("Hút năng lượng", V4PixelIcon.DrainCrystal, Color(0xFFE0B6FF), Color(0xFF503663)),
    REST("Nghỉ nhịp", V4PixelIcon.Heart, Color(0xFFBDE8A3), Color(0xFF2D5938)),
}

@Composable
internal fun SurvivalV4IntentMarker(intent: V4EnemyIntent, modifier: Modifier = Modifier) {
    val ink = if (intent == V4EnemyIntent.CHARGE || intent == V4EnemyIntent.DRAIN) intent.rim else V4BattleColors.Light
    SurvivalV4BattleMarker(intent.icon, intent.fill, intent.rim, ink, modifier)
}

@Composable
internal fun SurvivalV4BattleMarker(icon: V4PixelIcon, fill: Color, rim: Color, ink: Color, modifier: Modifier) {
    val shape = CutCornerShape(10.dp)
    Box(
        modifier.size(39.dp).background(fill, shape).border(2.dp, rim, shape)
            .padding(4.dp).border(1.dp, rim.copy(alpha = .45f), CutCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) { V4PixelMark(icon, ink, Modifier.size(20.dp)) }
}

@Composable
internal fun SurvivalV4CommandBoard(
    bottomAligned: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme.copy(
        primary = V4BattleColors.Rune,
        onPrimary = V4BattleColors.Light,
        primaryContainer = V4BattleColors.PaperInset,
        onPrimaryContainer = V4BattleColors.Ink,
        secondaryContainer = V4BattleColors.PaperInset,
        onSecondaryContainer = V4BattleColors.Ink,
        surface = V4BattleColors.Paper,
        onSurface = V4BattleColors.Ink,
        onSurfaceVariant = V4BattleColors.Rune,
        surfaceContainerLow = V4BattleColors.Paper,
        surfaceContainerHigh = V4BattleColors.PaperInset,
        surfaceVariant = V4BattleColors.PaperInset,
        outline = V4BattleColors.Frame,
        outlineVariant = V4BattleColors.Edge,
    )
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalContentColor provides V4BattleColors.Ink) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("v4_command_board")
                    .background(V4BattleColors.Rune, CommandPanelRim)
                    .border(1.dp, V4BattleColors.Light, CommandPanelRim)
                    .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 6.dp)
                    .background(Brush.verticalGradient(listOf(V4BattleColors.Paper, V4BattleColors.PaperInset)), V4KeyRim)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, if (bottomAligned) Alignment.Bottom else Alignment.CenterVertically),
                content = content,
            )
        }
    }
}

private val CommandPanelRim = SteppedCorners(4.dp)
internal val V4KeyRim: Shape = SteppedCorners(3.dp)
internal val V4KeyFace: Shape = SteppedCorners(2.dp)

internal data class V4KeyColors(val rim: Color, val face: Color, val highlight: Color, val ink: Color)

internal val V4AttackKeyColors = V4KeyColors(Color(0xFF69402F), Color(0xFFF0B767), Color(0xFFFFDC9A), Color(0xFF352116))
internal val V4CorrectKeyColors = V4KeyColors(Color(0xFF72532E), Color(0xFFFFE1A4), Color(0xFFFFF1C9), Color(0xFF442F19))
private val GuardKeyColors = V4KeyColors(Color(0xFF253046), Color(0xFF465971), Color(0xFF8FA4B9), V4BattleColors.Light)
internal val V4DisabledKeyColors = V4KeyColors(Color(0xFF807581), Color(0xFFD0C5C0), Color(0xFFE7DBD3), Color(0xFF514653))
internal val V4Action.commandColors get() = if (this == V4Action.ATTACK) V4AttackKeyColors else GuardKeyColors
internal val V4Action.commandIcon get() = if (this == V4Action.ATTACK) V4PixelIcon.Blades else V4PixelIcon.Shield

@Composable
internal fun SurvivalV4CommandKey(
    action: V4Action,
    modifier: Modifier,
    enabled: Boolean,
    prominent: Boolean,
    onClick: () -> Unit,
) {
    val colors = if (enabled) action.commandColors else V4DisabledKeyColors
    val icon = action.commandIcon
    val label: @Composable () -> Unit = {
        Text(action.label, color = colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
    }
    SurvivalV4PixelKey(
        modifier, colors, enabled, minHeight = if (prominent) 112.dp else 56.dp,
        padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        arrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        onClick = onClick,
    ) {
        if (prominent) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                V4PixelMark(icon, colors.ink, Modifier.size(30.dp))
                label()
            }
        } else {
            V4PixelMark(icon, colors.ink, Modifier.size(20.dp))
            label()
        }
    }
}

@Composable
internal fun SurvivalV4PixelKey(
    modifier: Modifier,
    colors: V4KeyColors,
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
        modifier.fillMaxWidth().heightIn(min = minHeight).clip(V4KeyRim).background(colors.rim)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 5.dp)
                .offset { IntOffset(0, travel.value.roundToPx()) }
                .background(if (pressed) colors.face.copy(alpha = .88f) else colors.face, V4KeyFace)
                .border(if (focused) 2.dp else 1.dp, colors.highlight, V4KeyFace).padding(padding),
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
