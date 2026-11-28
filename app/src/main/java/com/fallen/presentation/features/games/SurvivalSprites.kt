package com.fallen.presentation.features.games

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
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
) {
    val painter = remember(atlas, frame) { FighterFrame(atlas, fighter, frame) }
    Image(painter, null, modifier, alignment = Alignment.BottomCenter, colorFilter = colorFilter)
}

@Composable
internal fun SurvivalFighter.loadAtlas(): ImageBitmap = ImageBitmap.imageResource(atlas)

private const val mossTopPoseBoundary = 1000

private class FighterFrame(
    private val bitmap: ImageBitmap,
    fighter: SurvivalFighter,
    frame: Int,
) : Painter() {
    private val width = bitmap.width / 3
    private val column = frame % 3 * width
    private val columnLeft = if (fighter == SurvivalFighter.MOSS && frame == 2) mossTopPoseBoundary else column
    private val columnRight = if (fighter == SurvivalFighter.MOSS && frame == 1) mossTopPoseBoundary else column + width
    private val height = fighter.frameHeight
    private val baseline = if (frame < 3) fighter.firstRow else fighter.secondRow
    private val top = (baseline - height).coerceAtLeast(0)
    private val sourceHeight = baseline - top
    private val source = IntOffset(columnLeft, frame / 3 * (bitmap.height / 2) + top)
    override val intrinsicSize = Size(width.toFloat(), height.toFloat())

    override fun DrawScope.onDraw() {
        val horizontalScale = size.width / width
        val sourceWidth = columnRight - columnLeft
        val drawnHeight = (size.height * sourceHeight / height).roundToInt()
        val drawnWidth = (sourceWidth * horizontalScale).roundToInt()
        if (drawnWidth == 0 || drawnHeight == 0) return
        drawImage(
            bitmap,
            srcOffset = source,
            srcSize = IntSize(sourceWidth, sourceHeight),
            dstOffset = IntOffset(((columnLeft - column) * horizontalScale).roundToInt(), size.height.roundToInt() - drawnHeight),
            dstSize = IntSize(drawnWidth, drawnHeight),
            filterQuality = FilterQuality.Medium,
        )
    }
}
