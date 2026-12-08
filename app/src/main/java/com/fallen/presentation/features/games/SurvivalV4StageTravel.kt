package com.fallen.presentation.features.games

import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal fun v4StageEase(value: Float): Float {
    val fraction = value.coerceIn(0f, 1f)
    return fraction * fraction * (3f - 2f * fraction)
}

internal fun DrawScope.drawV4StagePan(
    from: ImageBitmap,
    fromCrop: IntRect,
    to: ImageBitmap,
    toCrop: IntRect,
    destination: IntSize,
    progress: Float,
) {
    val camera = v4StageEase((progress - .09f) / .75f)
    if (camera == 1f) {
        drawImage(to, toCrop.topLeft, toCrop.size, IntOffset.Zero, destination, filterQuality = FilterQuality.None)
        return
    }
    val blend = destination.width * .18f
    val edge = ((destination.width + blend) * (1f - camera) - blend).roundToInt()
    val oldX = minOf(0, edge + blend.roundToInt() - destination.width)
    val newX = edge.coerceAtLeast(0)
    drawImage(from, fromCrop.topLeft, fromCrop.size, IntOffset(oldX, 0), destination, filterQuality = FilterQuality.None)
    if (camera == 0f) return

    val blendedRight = edge + blend
    val fullColor = blendedRight.coerceIn(0f, size.width)
    if (fullColor < size.width) clipRect(left = fullColor) {
        drawImage(to, toCrop.topLeft, toCrop.size, IntOffset(newX, 0), destination, filterQuality = FilterQuality.None)
    }
    if (blendedRight <= 0f) return

    val stepHeight = size.height / 8f
    repeat(8) { row ->
        val top = (row * stepHeight).roundToInt().toFloat()
        val bottom = ((row + 1) * stepHeight).roundToInt().toFloat()
        val start = edge + blend * ((row * 3 + 1) % 5) / 20f
        val step = (blendedRight - start) / 4f
        repeat(4) { column ->
            val left = (start + step * column).roundToInt().toFloat().coerceIn(0f, size.width)
            val right = (start + step * (column + 1)).roundToInt().toFloat().coerceIn(0f, size.width)
            if (left < right) clipRect(left, top, right, bottom) {
                drawImage(
                    to, toCrop.topLeft, toCrop.size, IntOffset(newX, 0), destination,
                    alpha = (column + 1) / 5f, filterQuality = FilterQuality.None,
                )
            }
        }
    }
}
