package com.fallen.presentation.features.games

import android.icu.text.BreakIterator
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

internal fun survivalGlyphs(word: String): List<String> {
    val boundary = BreakIterator.getCharacterInstance(Locale.ROOT)
    boundary.setText(word)
    return buildList {
        var start = boundary.first()
        var end = boundary.next()
        while (end != BreakIterator.DONE) {
            add(word.substring(start, end))
            start = end
            end = boundary.next()
        }
    }
}

@Composable
internal fun SurvivalWordGather(
    turn: SurvivalTurn,
    clock: () -> Float,
    source: Offset?,
    book: Offset,
    modifier: Modifier,
) {
    val word = turn.castWord ?: return
    val color = strikeColor(turn)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val glyphs = remember(word, measurer, style) {
        val letters = survivalGlyphs(word)
        val groups = letters.chunked(((letters.size + 17) / 18).coerceAtLeast(1))
        groups.map { measurer.measure(it.joinToString(""), style = style, maxLines = 1) }
    }
    val width = remember(glyphs) { glyphs.sumOf { it.size.width }.toFloat() }
    val assembled = remember(word, measurer, style) { measurer.measure(word, style = style, maxLines = 1) }
    val shadow = remember { Shadow(Color(0xFF132418), Offset(1f, 2f), 6f) }
    Canvas(modifier.testTag("survival_cast_word").semantics { text = AnnotatedString(word) }) {
        val time = clock()
        val origin = source ?: Offset(size.width / 2f, size.height * .52f)
        val spread = (.78f * size.width / width.coerceAtLeast(1f)).coerceAtMost(1f)
        var left = -.5f * width * spread
        glyphs.forEachIndexed { index, glyph ->
            val advance = glyph.size.width * spread
            val start = Offset(
                origin.x.coerceIn(width * spread / 2f, size.width - width * spread / 2f) + left + advance / 2f,
                origin.y - 14.dp.toPx(),
            )
            left += advance
            val delay = 42f + index * (34f / glyphs.size.coerceAtLeast(1))
            val progress = segment(time, delay, turn.releaseMs - 96f)
            if (progress < 1f) {
                val arc = sin(PI.toFloat() * progress)
                val point = start + (book - start) * progress - Offset(0f, 21.dp.toPx() * arc)
                val alpha = segment(time, 0f, 34f) * (1f - segment(progress, .82f, 1f))
                val scale = spread * (1f - .55f * progress)
                drawLine(color.copy(alpha = alpha * arc * .48f), point + Offset(0f, 12.dp.toPx() * arc), point, 2.dp.toPx(), StrokeCap.Round)
                if (index % 2 == 0 && arc > 0f) {
                    val trail = point + Offset(-5.dp.toPx() * arc, 6.dp.toPx() * arc)
                    drawCircle(color.copy(alpha = alpha * arc * .66f), 1.5.dp.toPx(), trail)
                }
                scale(scale, pivot = point) {
                    val topLeft = point - Offset(glyph.size.width / 2f, glyph.size.height / 2f)
                    drawText(glyph, color, topLeft = topLeft, alpha = alpha, shadow = shadow)
                }
            }
        }
        val seal = segment(time, turn.releaseMs - 132f, turn.releaseMs - 74f)
        val fade = 1f - segment(time, turn.releaseMs - 42f, turn.releaseMs)
        if (seal > 0f) {
            val radius = (6.dp.toPx() + 12.dp.toPx() * seal) * (.75f + .25f * fade)
            drawCircle(color.copy(alpha = seal * fade * .43f), radius, book)
            drawCircle(color.copy(alpha = seal * fade), radius, book, style = Stroke(2.dp.toPx()))
            val halfSide = radius * .707f
            rotate(45f, book) {
                drawRect(color.copy(alpha = seal * fade), book - Offset(halfSide, halfSide), Size(2 * halfSide, 2 * halfSide), style = Stroke(1.dp.toPx()))
            }
            val wordScale = (.48f * size.width / assembled.size.width.coerceAtLeast(1)).coerceAtMost(.82f)
            val halfWord = assembled.size.width * wordScale / 2f
            val position = Offset(book.x.coerceIn(halfWord, size.width - halfWord), book.y - radius - 10.dp.toPx())
            scale(wordScale, pivot = position) {
                drawText(assembled, color, topLeft = position - Offset(assembled.size.width / 2f, assembled.size.height / 2f),
                    alpha = seal * fade, shadow = shadow)
            }
        }
    }
}
