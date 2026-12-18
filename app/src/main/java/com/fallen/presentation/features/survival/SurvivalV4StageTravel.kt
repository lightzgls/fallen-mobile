package com.fallen.presentation.features.survival

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun v4StageEase(value: Float): Float {
    val fraction = value.coerceIn(0f, 1f)
    return fraction * fraction * (3f - 2f * fraction)
}

internal fun DrawScope.drawV4PortalBackdrop(
    from: ImageBitmap,
    fromCrop: IntRect,
    to: ImageBitmap,
    toCrop: IntRect,
    destination: IntSize,
    progress: Float,
) {
    val arrived = progress >= .5f
    val image = if (arrived) to else from
    val crop = if (arrived) toCrop else fromCrop
    drawImage(image, crop.topLeft, crop.size, IntOffset.Zero, destination, filterQuality = FilterQuality.None)
}

internal fun DrawScope.drawV4Portal(feet: Offset, height: Float, opening: Float, time: Int) {
    val unit = (height / 30f).roundToInt().coerceAtLeast(1).toFloat()
    val width = v4StageEase(opening)
    if (width <= 0f) return
    val origin = feet - Offset(0f, unit * 15f)
    for (y in -14..14) {
        for (x in -8..8) {
            val radius = x * x / 64f + y * y / 196f
            if (radius > 1.18f) continue
            val pulse = (x + y + time / 85).mod(7)
            val color = when {
                radius > 1f -> Color(0xFF643CB2)
                radius > .78f -> if (pulse < 3) Color(0xFFF1D7FF) else Color(0xFFB481F5)
                pulse == 0 -> Color(0xFF8654CE)
                pulse < 3 -> Color(0xFF443377)
                else -> Color(0xFF241C48)
            }
            drawRect(color, origin + Offset((x - .5f) * unit * width, (y - .5f) * unit), Size(unit * width + .3f, unit + .3f))
        }
    }
    repeat(8) { index ->
        val rise = ((time / 45 + index * 7) % 35).toFloat()
        val side = if (index % 2 == 0) -1f else 1f
        val point = feet + Offset(side * (9f + index % 3) * unit * width, -rise * unit)
        drawRect(Color(0xFFD5B3FF).copy(alpha = (1f - rise / 36f) * width), point, Size(unit, unit))
    }
}

internal fun DrawScope.drawV4PortalFlash(progress: Float) {
    val strength = (1f - abs(progress - .5f) / .065f).coerceIn(0f, 1f)
    if (strength == 0f) return
    val unit = (size.width / 48f).roundToInt().coerceAtLeast(1).toFloat()
    val columns = (size.width / unit).toInt() + 1
    val rows = (size.height / unit).toInt() + 1
    repeat(rows) { row ->
        repeat(columns) { column ->
            val alpha = strength * if ((column + row) % 3 == 0) .92f else .78f
            drawRect(Color(0xFFE6CFFF).copy(alpha = alpha), Offset(column * unit, row * unit), Size(unit, unit))
        }
    }
}
