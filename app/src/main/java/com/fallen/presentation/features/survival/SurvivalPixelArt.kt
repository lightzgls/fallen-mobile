package com.fallen.presentation.features.survival

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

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

internal class SteppedCorners(private val step: Dp) : Shape {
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
