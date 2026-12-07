package com.fallen.presentation.features.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val gold = Color(0xFFFFCF79)
private val paleGold = Color(0xFFFFEDB0)
private val ember = Color(0xFFFF8B57)
private val ice = Color(0xFF9DE8FF)
private val violet = Color(0xFFD9A3FF)
private val leaf = Color(0xFFBDE8A3)

internal fun DrawScope.drawV4EnemyIntent(intent: String?, hero: Offset, enemy: Offset, progress: Float) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    when (intent) {
        "CHARGE" -> {
            for (i in 0..6) {
                val travel = (progress + i / 7f) % 1f
                val spacing = unit * (15f - travel * 11f)
                val point = enemy + Offset(cos(i * 2.4f) * spacing, unit * (9f - 27f * travel))
                pixelStar(point, unit, if (i % 2 == 0) gold else ember)
            }
        }
        "SHIELD" -> {
            val height = unit * 1.5f
            for (row in 0..16) {
                val inset = abs(row - 8) / 3
                val point = enemy + Offset((-20 + inset * 3) * unit, (row - 8) * height)
                pixel(point, unit * 2f, ice.copy(alpha = 1f - .45f * progress))
                pixel(point + Offset(unit * 2f, 0f), unit, Color(0xFF52A9CB))
            }
            pixelStar(enemy - Offset(17 * unit, 2 * unit), unit, ice)
        }
        "DRAIN" -> {
            for (index in 0..7) {
                val travel = (progress * 1.4f + index / 8f) % 1f
                val center = hero + (enemy - hero) * travel
                val wave = sin(travel * 11f + index) * unit * 7f
                pixelStar(center + Offset(0f, wave), unit, violet.copy(alpha = .48f + travel * .52f))
            }
        }
        "REST" -> {
            for (i in 0..4) {
                val rise = (progress + i / 5f) % 1f
                pixelStar(enemy + Offset((i - 2) * 7f * unit, (8f - rise * 25f) * unit), unit, leaf)
            }
        }
        else -> Unit
    }
}

internal fun DrawScope.drawV4Celebration(center: Offset, progress: Float) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    pixelBurst(center, unit, progress, gold, 10)
    if (progress in 0.2f..0.72f) {
        pixelStar(center - Offset(17 * unit, 18 * unit), unit * 2f, paleGold)
        pixelStar(center + Offset(21 * unit, -13 * unit), unit * 1.5f, paleGold)
    }
}

internal fun DrawScope.drawV4BossDust(ground: Offset, progress: Float) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    for (index in 0..15) {
        val direction = if (index % 2 == 0) -1 else 1
        val travel = (progress * 1.3f - (index / 2) * .047f).coerceIn(0f, 1f)
        if (travel <= 0f || travel >= 1f) continue
        val x = direction * unit * (7f + travel * (19f + index))
        val y = -unit * (4f + (28f + index % 4 * 4f) * sin(travel * PI.toFloat()))
        val color = if (index % 3 == 0) ember else gold
        pixel(ground + Offset(x, y), unit * (if (index % 3 == 0) 3f else 2f), color.copy(alpha = 1f - travel))
    }
}

private fun DrawScope.pixelBurst(center: Offset, unit: Float, progress: Float, color: Color, count: Int) {
    for (index in 0 until count) {
        val angle = (index * 2 * PI / count).toFloat()
        val radius = unit * (6f + progress * (22f + (index % 3) * 4f))
        val point = center + Offset(cos(angle) * radius, sin(angle) * radius)
        pixelStar(point, unit, color.copy(alpha = 1f - .86f * progress))
    }
}

private fun DrawScope.pixelStar(center: Offset, unit: Float, color: Color) {
    pixel(center - Offset(unit, 0f), unit, color)
    pixel(center + Offset(unit, 0f), unit, color)
    pixel(center - Offset(0f, unit), unit, color)
    pixel(center + Offset(0f, unit), unit, color)
    pixel(center, unit, color)
}

private fun DrawScope.pixel(center: Offset, unit: Float, color: Color) {
    val x = ((center.x - unit / 2f) / unit).roundToInt() * unit
    val y = ((center.y - unit / 2f) / unit).roundToInt() * unit
    drawRect(color, Offset(x, y), Size(unit, unit))
}
