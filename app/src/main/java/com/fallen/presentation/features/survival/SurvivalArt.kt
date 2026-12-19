package com.fallen.presentation.features.survival

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal data class Sprite(
    val file: String,
    val width: Int,
    val height: Int,
    val baseY: Int,
    val scale: Int = 1,
    val idleFrameMs: Int = 125,
)

internal val wizard = Sprite("wizard", 231, 190, 141)
internal val fireBallSprite = Sprite("fire_ball", 46, 46, 23, 2)
internal val ultimateSprite = Sprite("ultimate_explosion", 192, 144, 121)
internal val enemies = mapOf(
    "MUSHROOM" to Sprite("mushroom", 150, 150, 101),
    "GOBLIN" to Sprite("goblin", 150, 150, 101),
    "GOBLIN_ELITE" to Sprite("goblin_elite", 150, 150, 101),
    "BAT" to Sprite("bat", 87, 87, 66),
    "SKELETON" to Sprite("skeleton", 150, 150, 101),
    "SKELETON_ELITE" to Sprite("skeleton_elite", 150, 150, 101),
    "SEA_SLIME" to Sprite("slime", 156, 156, 87, 2),
    "CRAB" to Sprite("crab", 32, 32, 31, 2, 167),
    "CRAB_ELITE" to Sprite("crab_elite", 32, 32, 31, 2, 167),
    "WALKING_CACTUS" to Sprite("cactus", 32, 32, 31, 2, 167),
    "SCORPION_ELITE" to Sprite("scorpion_elite", 32, 32, 31, 2, 167),
    "FIRE_WORM" to Sprite("fire_worm", 90, 90, 58, 2),
)
internal val enemyColors = mapOf(
    "GOBLIN_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .36f, .82f, 0f, 0f, 0f,
        .66f, .12f, 0f, 0f, 0f,
        .14f, .10f, .76f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "SKELETON_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        1.06f, 0f, .15f, 0f, 0f,
        0f, .83f, 0f, 0f, 0f,
        .38f, 0f, .82f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "CRAB_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .34f, 0f, .60f, 0f, 0f,
        .18f, .80f, 0f, 0f, 0f,
        .84f, 0f, .20f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "SEA_SLIME" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .58f, 0f, 0f, 0f, 0f,
        0f, .59f, .33f, 0f, 0f,
        0f, .86f, .46f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
)

internal data class SurvivalClip(val image: ImageBitmap, val bounds: IntRect)
internal data class ActorArt(val idle: SurvivalClip, val attack: SurvivalClip, val hit: SurvivalClip, val death: SurvivalClip)
internal data class WizardArt(
    val actor: ActorArt,
    val run: SurvivalClip,
    val guard: SurvivalClip,
    val ultimate: SurvivalClip,
    val victory: SurvivalClip,
)
internal data class FireBallArt(val move: SurvivalClip, val explosion: SurvivalClip)
internal data class Scene(
    val background: ImageBitmap,
    val wizard: WizardArt,
    val enemy: ActorArt,
    val intents: Map<String, SurvivalClip>,
    val fireBall: FireBallArt?,
    val ultimate: SurvivalClip,
)
internal class SurvivalArt(private val assets: AssetManager) {
    private val bitmaps = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val clipBounds = LruCache<String, IntRect>(96)
    private val portraits = LruCache<String, IntRect>(12)

    private fun bitmap(file: String): Bitmap =
        bitmaps.get(file) ?: assets.open("survival/$file.png").use { stream ->
            BitmapFactory.decodeStream(stream).also {
                it.prepareToDraw()
                bitmaps.put(file, it)
            }
        }

    fun load(file: String): ImageBitmap = bitmap(file).asImageBitmap()

    fun clip(file: String, frameWidth: Int): SurvivalClip {
        val image = bitmap(file)
        val bounds = clipBounds.get(file) ?: image.frameBounds(frameWidth).also { clipBounds.put(file, it) }
        return SurvivalClip(image.asImageBitmap(), bounds)
    }

    fun portrait(enemyId: String?): BitmapPainter? {
        val sprite = if (enemyId == null) wizard else enemies[enemyId] ?: return null
        val image = bitmap(sprite.file)
        val bounds = portraits.get(sprite.file) ?: image.frameBounds(sprite.width, firstFrameOnly = true)
            .also { portraits.put(sprite.file, it) }
        val portraitSize = if (enemyId == null) (bounds.height * .5f).roundToInt() else maxOf(bounds.width, bounds.height)
        val side = portraitSize.coerceIn(1, minOf(sprite.width, sprite.height))
        val center = bounds.center.x + if (enemyId == null) 5 else 0
        val left = (center - side / 2).coerceIn(0, sprite.width - side)
        val top = (bounds.top - ((side - bounds.height) / 2).coerceAtLeast(2)).coerceIn(0, sprite.height - side)
        return BitmapPainter(image.asImageBitmap(), IntOffset(left, top), IntSize(side, side), FilterQuality.None)
    }
}

private fun Bitmap.frameBounds(frameWidth: Int, firstFrameOnly: Boolean = false): IntRect {
    val row = IntArray(width)
    var left = frameWidth
    var top = height
    var right = 0
    var bottom = 0
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0 until if (firstFrameOnly) frameWidth else width) {
            if (row[x] ushr 24 == 0) continue
            val frameX = x % frameWidth
            left = minOf(left, frameX)
            top = minOf(top, y)
            right = maxOf(right, frameX + 1)
            bottom = y + 1
        }
    }
    return if (right == 0) IntRect(0, 0, frameWidth, height) else IntRect(left, top, right, bottom)
}
