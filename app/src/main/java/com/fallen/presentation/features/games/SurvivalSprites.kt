package com.fallen.presentation.features.games

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.fallen.R
import kotlin.math.roundToInt

internal enum class SurvivalFighter(val atlas: Int, val frameHeight: Int, val firstRow: Int, val secondRow: Int) {
    EXPLORER(R.drawable.survival_explorer_poses, 494, 484, 493),
    MOSS(R.drawable.survival_moss_poses, 470, 484, 454),
    DRAGON(R.drawable.survival_dragon_poses, 376, 440, 424),
}

internal data class SurvivalArt(val explorer: ImageBitmap, val moss: ImageBitmap, val dragon: ImageBitmap)

@Composable
internal fun rememberSurvivalArt(): SurvivalArt {
    val explorer = SurvivalFighter.EXPLORER.loadAtlas()
    val moss = SurvivalFighter.MOSS.loadAtlas()
    val dragon = SurvivalFighter.DRAGON.loadAtlas()
    return remember(explorer, moss, dragon) { SurvivalArt(explorer, moss, dragon) }
}

@Composable
internal fun SurvivalSprite(
    fighter: SurvivalFighter,
    atlas: ImageBitmap,
    frame: Int,
    modifier: Modifier,
    colorFilter: ColorFilter?,
    breath: State<Float>? = null,
) {
    val idle = rememberUpdatedState(breath)
    val poses = remember(atlas, fighter) { List(6) { FighterFrame(atlas, fighter, it, idle) } }
    Image(poses[frame], null, modifier, alignment = Alignment.BottomCenter, colorFilter = colorFilter)
}

@Composable
internal fun SurvivalFighter.loadAtlas(): ImageBitmap = ImageBitmap.imageResource(atlas)

private const val mossTopPoseBoundary = 1000

private class FighterFrame(
    private val bitmap: ImageBitmap,
    fighter: SurvivalFighter,
    frame: Int,
    private val breath: State<State<Float>?>,
) : Painter() {
    private val width = bitmap.width / 3
    private val column = frame % 3 * width
    private val columnLeft = if (fighter == SurvivalFighter.MOSS && frame == 2) mossTopPoseBoundary else column
    private val columnRight = if (fighter == SurvivalFighter.MOSS && frame == 1) mossTopPoseBoundary else column + width
    private val height = fighter.frameHeight
    private val baseline = if (frame < 3) fighter.firstRow else fighter.secondRow
    private val top = (baseline - height).coerceAtLeast(0)
    private val sourceHeight = baseline - top
    private val sourceWidth = columnRight - columnLeft
    private val source = IntOffset(columnLeft, frame / 3 * (bitmap.height / 2) + top)
    private val idleMesh by lazy(LazyThreadSafetyMode.NONE) {
        IdleMesh(Bitmap.createBitmap(bitmap.asAndroidBitmap(), source.x, source.y, sourceWidth, sourceHeight), fighter)
    }
    override val intrinsicSize = Size(width.toFloat(), height.toFloat())

    override fun DrawScope.onDraw() {
        val horizontalScale = size.width / width
        val drawnHeight = (size.height * sourceHeight / height).roundToInt()
        val drawnWidth = (sourceWidth * horizontalScale).roundToInt()
        if (drawnWidth == 0 || drawnHeight == 0) return
        val left = ((columnLeft - column) * horizontalScale).roundToInt()
        val top = size.height.roundToInt() - drawnHeight
        val swell = breath.value?.value
        if (swell != null) {
            idleMesh.draw(this, left, top, drawnWidth, drawnHeight, swell)
            return
        }
        drawImage(
            bitmap,
            srcOffset = source,
            srcSize = IntSize(sourceWidth, sourceHeight),
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(drawnWidth, drawnHeight),
            filterQuality = FilterQuality.Medium,
        )
    }
}

private class IdleMesh(private val bitmap: Bitmap, fighter: SurvivalFighter) {
    private val columns = 8
    private val rows = 10
    private val vertices = FloatArray((columns + 1) * (rows + 1) * 2)
    private val movement = FloatArray(vertices.size)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        for (row in 0 until rows * 4 / 5) {
            val y = row.toFloat() / rows
            for (column in 0..columns) {
                val x = column.toFloat() / columns
                val index = (row * (columns + 1) + column) * 2
                val lift = 1f - y / .8f
                when (fighter) {
                    SurvivalFighter.EXPLORER -> {
                        val hair = zone(x, y, .49f, .10f, .24f, .20f)
                        val cloak = zone(x, y, .27f, .50f, .26f, .34f)
                        movement[index] = -.028f * cloak - .013f * hair + .005f * lift
                        movement[index + 1] = -.015f * lift + .023f * cloak
                    }
                    SurvivalFighter.MOSS -> {
                        val leaves = zone(x, y, .56f, .29f, .55f, .45f)
                        movement[index] = .034f * leaves
                        movement[index + 1] = -.021f * leaves - .006f * lift
                    }
                    SurvivalFighter.DRAGON -> {
                        val wings = zone(x, y, .69f, .29f, .48f, .43f)
                        movement[index] = .016f * wings
                        movement[index + 1] = -.033f * wings - .009f * lift
                    }
                }
            }
        }
    }

    fun draw(scope: DrawScope, left: Int, top: Int, width: Int, height: Int, swell: Float) {
        for (row in 0..rows) {
            for (column in 0..columns) {
                val index = (row * (columns + 1) + column) * 2
                vertices[index] = left + width * (column.toFloat() / columns + swell * movement[index])
                vertices[index + 1] = top + height * (row.toFloat() / rows + swell * movement[index + 1])
            }
        }
        scope.drawContext.canvas.nativeCanvas.drawBitmapMesh(bitmap, columns, rows, vertices, 0, null, 0, paint)
    }

    private fun zone(x: Float, y: Float, centerX: Float, centerY: Float, width: Float, height: Float): Float {
        val dx = (x - centerX) / width
        val dy = (y - centerY) / height
        return (1f - dx * dx - dy * dy).coerceAtLeast(0f)
    }
}
