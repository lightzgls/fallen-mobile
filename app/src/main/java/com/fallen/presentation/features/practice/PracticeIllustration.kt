package com.fallen.presentation.features.practice

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private val honey = Color(0xFFFFBE38)

@Composable
internal fun PracticeIllustration(
    listen: Boolean,
    words: List<Word>,
    sample: String,
    speaking: Boolean,
    canPreview: Boolean,
    onPreview: () -> Unit,
    showLetters: Boolean = true,
) {
    val motion = !LocalStudyPreferences.current.reduceMotion
    val phase = remember { Animatable(0f) }
    LaunchedEffect(listen, words, speaking, motion) {
        phase.snapTo(0f)
        if (!motion) return@LaunchedEffect
        if (!listen) phase.animateTo(1f, tween(800))
        else if (speaking) phase.animateTo(1f, infiniteRepeatable(tween(460, easing = LinearEasing)))
    }
    val ink = Ink
    val accent = Primary
    val wash = Tint
    val paper = White
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val interaction = if (listen) Modifier.clickable(enabled = canPreview, onClickLabel = "Nghe thử", role = Role.Button, onClick = onPreview)
        else Modifier.clearAndSetSemantics { }
        Box(Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(1.62f).then(interaction)) {
            Canvas(Modifier.matchParentSize()) {
                val scale = size.width / 340f
                scale(scale, scale, Offset.Zero) {
                    val tick = phase.value
                    drawOval(wash, Offset(21f, 31f), Size(298f, 146f))
                    drawCircle(wash, 82f, Offset(163f, 96f))
                    val sparkle = 10f + 1.5f * sin(tick * 2f * PI).toFloat()
                    star(Offset(52f, 16f), sparkle)
                    if (listen) star(Offset(305f, 176f), sparkle * .85f)
                    if (listen) {
                        headphones(tick)
                    } else {
                        repeat(2) { index ->
                            val y = if (index == 0) 60f else 149f
                            val connector = Path().apply {
                                moveTo(117f, y)
                                quadraticTo(170f, y - 16f, 223f, y)
                            }
                            drawPath(connector, accent, style = Stroke(
                                width = 2.6f, cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f), -24f * tick),
                            ))
                            for (x in listOf(117f, 223f)) drawCircle(accent, 4f, Offset(x, y))
                        }
                        star(Offset(287f, 12f), 7f)
                    }
                }
            }
            if (!listen) {
                Column(Modifier.fillMaxSize().padding(vertical = 4.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    repeat(2) { i ->
                        val word = words.getOrNull(i)
                        val meaning = word?.meanings?.firstOrNull()?.text?.substringBefore(';')?.substringBefore(',')
                        Box(Modifier.fillMaxWidth()) {
                            ExampleTile(Modifier.align(Alignment.CenterStart).fillMaxWidth(.34f), word?.spelling, if (i == 0) -5f else 3f, paper, ink, i)
                            ExampleTile(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.34f), meaning, if (i == 0) 3f else -3f, if (i == 0) Color(0xFFFFE6A1) else Color(0xFFD9DCFF), Color(0xFF192B48), i)
                        }
                    }
                }
            }
        }
        if (listen) {
            if (showLetters) PreviewLetters(sample, speaking, motion)
        } else Text(stringResource(R.string.n_5_cap_moi_luot), color = Ink, style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewLetters(sample: String, speaking: Boolean, motion: Boolean) {
    val letters = sample.trim()
    var revealed by remember(letters) { mutableIntStateOf(0) }
    LaunchedEffect(letters, speaking, motion) {
        if (speaking && motion) {
            revealed = 0
            for (i in letters.indices) {
                revealed = i + 1
                delay(360L / letters.length)
            }
        } else if (speaking || revealed > 0) revealed = letters.length
    }
    val accent = Primary
    FlowRow(
        Modifier.fillMaxWidth().clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        letters.forEachIndexed { i, letter ->
            Box(Modifier.size(if (letters.length > 8) 26.dp else 34.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawRoundRect(accent.copy(alpha = .62f), cornerRadius = CornerRadius(7.dp.toPx()), style = Stroke(1.dp.toPx()))
                }
                if (i < revealed) Text(letter.toString(), color = Ink, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ExampleTile(modifier: Modifier, label: String?, angle: Float, fill: Color, ink: Color, index: Int) {
    Box(modifier.aspectRatio(1.8f).rotate(angle)) {
        val outline = Primary
        Canvas(Modifier.matchParentSize()) {
            val corner = CornerRadius(12.dp.toPx())
            drawRoundRect(outline.copy(.2f), Offset(0f, 5.dp.toPx()), size, corner)
            drawRoundRect(fill, cornerRadius = corner)
            drawRoundRect(outline, cornerRadius = corner, style = Stroke(1.6.dp.toPx()))
        }
        if (label.isNullOrBlank()) {
            FallenIcon(if (index == 0) AppIcon.Bookmark else AppIcon.Decks, Modifier.align(Alignment.Center), tint = ink)
        } else {
            Text(label, Modifier.align(Alignment.Center).padding(horizontal = 6.dp), color = ink,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = when {
                    label.length > 14 -> MaterialTheme.typography.labelLarge
                    label.length > 10 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleLarge
                })
        }
    }
}

private fun DrawScope.star(center: Offset, radius: Float) {
    val path = Path().apply {
        moveTo(0f, -radius)
        quadraticTo(1f, -1f, radius, 0f)
        quadraticTo(1f, 1f, 0f, radius)
        quadraticTo(-1f, 1f, -radius, 0f)
        quadraticTo(-1f, -1f, 0f, -radius)
    }
    translate(center.x, center.y) { drawPath(path, honey) }
}

private fun DrawScope.headphones(tick: Float) {
    val rim = Color(0xFF213578)
    val blue = Color(0xFF4659CB)
    val light = Color(0xFFAAB9FF)
    fun band(color: Color, width: Float, start: Float, length: Float) {
        drawArc(color, start, length, false, Offset(79f, 16f), Size(182f, 192f), style = Stroke(width, cap = StrokeCap.Round))
    }
    band(rim, 18f, 176f, 188f)
    band(blue, 13f, 176f, 188f)
    band(rim, 17f, 247f, 46f)
    band(light, 12f, 247f, 46f)
    for (side in listOf(-1f, 1f)) {
        val pivot = Offset(170f + side * 77f, 130f)
        rotate(side * -8f, pivot) {
            fun pad(offset: Float, w: Float, h: Float, color: Color) {
                val pos = pivot + Offset(side * offset - w / 2, -h / 2)
                drawOval(color, pos, Size(w, h))
                drawOval(rim, pos, Size(w, h), style = Stroke(2.4f))
            }
            pad(9f, 53f, 75f, blue)
            pad(0f, 40f, 83f, honey)
            pad(-6f, 38f, 86f, light)
            pad(-14f, 20f, 62f, blue)
        }
    }
    for (i in -4..4) {
        val amplitude = (5 - kotlin.math.abs(i)) * 5f
        val height = amplitude * (.8f + .2f * sin(tick * 2 * PI + i).toFloat())
        val x = 170f + i * 10f
        drawLine(if (i in -1..1) honey else blue, Offset(x, 130f - height), Offset(x, 130f + height), 5.5f, StrokeCap.Round)
    }
    rotate(-9f, Offset(295f, 40f)) {
        drawLine(honey, Offset(284f, 49f), Offset(284f, 30f), 4f)
        drawLine(honey, Offset(284f, 32f), Offset(302f, 30f), 6f)
        drawLine(honey, Offset(300f, 48f), Offset(300f, 29f), 4f)
        drawOval(honey, Offset(274f, 45f), Size(12f, 9f))
        drawOval(honey, Offset(290f, 44f), Size(12f, 9f))
    }
}
