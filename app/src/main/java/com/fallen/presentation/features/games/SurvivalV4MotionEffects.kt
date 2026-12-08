package com.fallen.presentation.features.games

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val V4Action.spellColor get() = if (this == V4Action.ATTACK) violet else ice

@Composable
internal fun SurvivalV4AnswerFlight(
    cast: V4AnswerCast,
    elapsed: State<Float>,
    source: Offset?,
    book: Offset,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    val glyphs = remember(cast.word, measurer) {
        val letters = survivalGlyphs(cast.word)
        letters.chunked(((letters.size + 11) / 12).coerceAtLeast(1)).map {
            measurer.measure(it.joinToString(""), TextStyle(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold), softWrap = false)
        }
    }
    val totalWidth = remember(glyphs) { glyphs.sumOf { it.size.width }.coerceAtLeast(1) }
    val shadow = remember { Shadow(Color(0xFF1C142E), Offset(1f, 2f), 4f) }
    val color = cast.action.spellColor
    Canvas(modifier.testTag("v4_answer_to_book").semantics {
        stateDescription = "Đáp án bay vào sách: ${cast.word}"
    }) {
        val progress = ((elapsed.value - cast.beat.startsAt) / (cast.releaseAt - cast.beat.startsAt)).coerceIn(0f, 1f)
        val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
        val origin = source ?: Offset(size.width / 2f, size.height * .76f)
        val fit = minOf(1f, size.width * .44f / totalWidth)
        val width = totalWidth * fit
        var left = origin.x.coerceIn(width / 2f, size.width - width / 2f) - width / 2f
        glyphs.forEachIndexed { index, glyph ->
            val advance = glyph.size.width * fit
            val start = Offset(left + advance / 2f, origin.y)
            left += advance
            val stagger = index * .16f / glyphs.size
            val flight = ((progress - stagger) / (1f - stagger)).coerceIn(0f, 1f)
            val arc = sin(flight * PI.toFloat())
            val point = start + (book - start) * flight + Offset(24.dp.toPx() * arc, -7.dp.toPx() * arc)
            val alpha = minOf(1f, flight * 14f, (1f - flight) * 9f)
            if (alpha > 0f) {
                pixelStar(point + Offset(unit * 2f, unit * 5f), unit, color.copy(alpha = alpha * .7f))
                scale(fit * (1f - .55f * flight), pivot = point) {
                    drawText(glyph, color = color, topLeft = point - Offset(glyph.size.width / 2f, glyph.size.height / 2f),
                        alpha = alpha, shadow = shadow)
                }
            }
        }
        if (progress > .72f) {
            val charge = (progress - .72f) / .28f
            pixelBurst(book, unit, charge, color, 6)
            pixelStar(book, unit * (1f + charge * 2f), Color.White)
        }
    }
}

internal fun DrawScope.drawV4IntentPreview(intent: V4EnemyIntent, feet: Offset, frame: Int) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    val center = feet - Offset(0f, size.height * .13f)
    when (intent) {
        V4EnemyIntent.ATTACK -> {
            for (index in 0..2) {
                val point = feet - Offset((8 + index * 7) * unit, (1 + (frame + index) % 3) * unit)
                pixel(point, unit * 2f, ember)
                pixel(point - Offset(unit * 2f, unit), unit, paleGold)
            }
        }
        V4EnemyIntent.REST -> {
            for (index in 0..2) {
                val rise = (frame + index * 4) % 12
                val point = feet + Offset((index - 1) * unit * 10f, -unit * (27f + rise))
                pixelStar(point, unit, leaf.copy(alpha = 1f - rise / 17f))
            }
        }
        V4EnemyIntent.SHIELD -> drawV4EnemyIntent("SHIELD", center, center, .92f)
        V4EnemyIntent.DRAIN -> {
            for (index in 0..2) {
                val step = (frame + index * 3) % 9
                val point = center - Offset(unit * (14f + step * 3f), unit * (index - 1) * 5f)
                pixelStar(point, unit, violet.copy(alpha = 1f - step / 12f))
            }
        }
        V4EnemyIntent.CHARGE -> drawV4EnemyIntent("CHARGE", center, center, (frame % 8) / 8f)
    }
}

internal fun DrawScope.drawV4AnswerSpell(cast: V4AnswerCast, time: Int, book: Offset, enemy: Offset, shield: Offset) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    val color = cast.action.spellColor
    val sinceRelease = time - cast.releaseAt
    val sinceContact = time - cast.beat.hitsAt
    if (sinceRelease < 88) pixelBurst(book, unit, sinceRelease / 88f, color, 7)
    if (cast.action == V4Action.GUARD) {
        val open = (sinceRelease / 70f).coerceIn(.2f, 1f)
        val fade = (1f - (time - cast.beat.endsAt + 80) / 80f).coerceIn(0f, 1f)
        for (row in -10..10) {
            if (abs(row) > 10 * open) continue
            val tip = shield + Offset(-unit * abs(row) * .9f, row * unit * 2f)
            pixel(tip - Offset(2f * unit, 0f), unit * 4f, Color(0xFF4091B8).copy(alpha = fade))
            pixel(tip, unit * 2f, ice.copy(alpha = fade))
        }
        if (cast.beat.kind == V4BeatKind.ENEMY_ATTACK && sinceContact in 0 until 135) {
            pixelBurst(shield, unit, sinceContact / 135f, ice, 9)
        }
    } else if (sinceContact < 0) {
        val flight = sinceRelease.toFloat() / (cast.beat.hitsAt - cast.releaseAt)
        for (index in 5 downTo 0) {
            val trail = (flight - index * .055f).coerceAtLeast(0f)
            val point = book + (enemy - book) * trail - Offset(0f, sin(trail * PI.toFloat()) * 15f * unit)
            pixelStar(point, unit * (3f - index * .36f), color.copy(alpha = 1f - index * .14f))
            if (index == 0) pixel(point, unit * 2f, Color.White)
        }
    } else if (sinceContact < 150) {
        pixelBurst(enemy, unit * 1.6f, sinceContact / 150f, color, 12)
    }
}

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

internal fun DrawScope.drawV4BossDust(ground: Offset, progress: Float, opacity: Float = 1f) {
    val unit = (size.width / 384f).roundToInt().coerceAtLeast(1).toFloat()
    for (index in 0..15) {
        val direction = if (index % 2 == 0) -1 else 1
        val travel = (progress * 1.3f - (index / 2) * .047f).coerceIn(0f, 1f)
        if (travel <= 0f || travel >= 1f) continue
        val x = direction * unit * (7f + travel * (19f + index))
        val y = -unit * (4f + (28f + index % 4 * 4f) * sin(travel * PI.toFloat()))
        val color = if (index % 3 == 0) ember else gold
        pixel(ground + Offset(x, y), unit * (if (index % 3 == 0) 3f else 2f), color.copy(alpha = (1f - travel) * opacity))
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
