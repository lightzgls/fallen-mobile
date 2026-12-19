package com.fallen.presentation.features.survival

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val SurvivalRun.isRestCheckpoint: Boolean
    get() = status == SurvivalStatus.CHECKPOINT && rest && draft == null

internal object SurvivalCampArrival {
    const val runDuration = 600
    const val duration = 1480
    private val starts = intArrayOf(0, runDuration, 730, 880, 1020, 1160, 1360)

    fun phaseAt(time: Int): Int = starts.indexOfLast { it <= time }.coerceAtLeast(0)
}

private const val wizardFrameWidth = 231
private const val wizardGround = 141
private val wizardFrame = IntRect(0, 0, wizardFrameWidth, 190)

private data class CampArt(
    val background: ImageBitmap,
    val running: ImageBitmap,
    val standing: ImageBitmap,
    val kneeling: ImageBitmap,
    val fire: ImageBitmap,
)

@Composable
internal fun SurvivalCampBackdrop(
    artwork: SurvivalArt,
    background: String,
    motion: SurvivalMotion,
    arriving: Boolean,
    onArrived: () -> Unit,
) {
    val art by key(background) {
        produceState<CampArt?>(null, artwork) {
            value = withContext(Dispatchers.IO) {
                CampArt(
                    artwork.load(background.lowercase() + "_scene"), artwork.load("wizard_run"),
                    artwork.load("wizard_hit"), artwork.load("wizard_death"), artwork.load("camp_arrival"),
                )
            }
        }
    }
    val elapsed = remember(background) { Animatable(0f) }
    val finish by rememberUpdatedState(onArrived)
    LaunchedEffect(art, arriving, motion) {
        if (art == null || !arriving) return@LaunchedEffect
        elapsed.snapTo(0f)
        val duration = SurvivalCampArrival.duration
        withContext(BattlePace) {
            elapsed.animateTo(duration.toFloat(), tween(motion.survivalBattleDuration(duration), easing = LinearEasing))
        }
        finish()
    }

    val scene = art ?: return
    val phase by remember(elapsed, arriving) {
        derivedStateOf { SurvivalCampArrival.phaseAt(if (arriving) elapsed.value.toInt() else SurvivalCampArrival.duration) }
    }
    Box(Modifier.fillMaxSize().testTag("survival_rest_backdrop_$background")) {
        Canvas(
            Modifier.fillMaxSize().testTag("survival_rest_arrival_$phase").drawWithCache {
                val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val crop = arenaCrop(scene.background, destination, verticalBias = .43f)
                val shade = Brush.verticalGradient(listOf(.88f, .18f, .04f, .32f, .92f).map {
                    SurvivalBattleColors.Night.copy(alpha = it)
                })
                val stageWidth = minOf(size.width * .96f, size.height * .66f, 580.dp.toPx())
                val stageLeft = (size.width - stageWidth) / 2f
                val groundFraction = if (background == "CAMPFIRE_BEACH") .545f else .52f
                val ground = size.height * ((scene.background.height * groundFraction - crop.top) / crop.height)
                    .coerceIn(.32f, .68f)
                val scale = stageWidth / wizardFrameWidth
                val wizardOrigin = Offset(stageLeft + 5f * scale, ground - wizardGround * scale)
                val fireOrigin = Offset(stageLeft, ground - 134f * scale)
                val glow = Brush.radialGradient(
                    listOf(Color(0x80FF9B3F), Color.Transparent),
                    center = Offset(stageLeft + 186 * scale, ground - 10 * scale),
                    radius = stageWidth * .26f,
                )
                onDrawBehind {
                    val time = if (arriving) elapsed.value.toInt() else SurvivalCampArrival.duration
                    val pose = SurvivalCampArrival.phaseAt(time)
                    drawImage(scene.background, srcOffset = crop.topLeft, srcSize = crop.size,
                        dstSize = destination, filterQuality = FilterQuality.None)
                    drawRect(shade)
                    if (pose >= 2) {
                        drawRect(glow, alpha = if (pose == 2) .38f else 1f)
                        drawCampPart(scene.fire, pose + 1, IntRect(162, 0, 210, 134), fireOrigin, scale)
                    }
                    when (pose) {
                        0 -> {
                            val progress = time.toFloat() / SurvivalCampArrival.runDuration
                            val slowing = 1f - (1f - progress) * (1f - progress)
                            val origin = wizardOrigin + Offset(-68f * (1f - slowing) * scale, 0f)
                            drawCampPart(scene.running, time / 75, wizardFrame, origin, scale)
                        }
                        1, 2 -> drawCampPart(scene.standing, 0, wizardFrame, wizardOrigin, scale)
                        3 -> drawCampPart(scene.standing, 1, wizardFrame, wizardOrigin, scale)
                        else -> drawSeatedWizard(scene, wizardOrigin, scale, settling = pose == 4)
                    }
                }
            },
        ) {}
    }
}

private fun DrawScope.drawSeatedWizard(art: CampArt, origin: Offset, scale: Float, settling: Boolean) {
    drawCampPart(art.standing, 0, IntRect(82, 55, 93, 74), origin, scale, IntOffset(87, 55))
    drawCampPart(art.standing, 0, IntRect(84, 74, 86, 141), origin, scale, IntOffset(89, 74))
    drawCampPart(art.kneeling, 5, IntRect(93, 108, 128, 135), origin, scale)
    drawCampPart(art.kneeling, 5, IntRect(93, 135, 124, 141), origin, scale)
    drawCampPart(art.standing, 0, IntRect(116, 127, 130, 141), origin, scale, IntOffset(123, 127))
    val head = if (settling) IntOffset(103, 84) else IntOffset(103, 87)
    drawCampPart(art.standing, 0, IntRect(93, 60, 120, 84), origin, scale, head)
}

private fun DrawScope.drawCampPart(
    image: ImageBitmap,
    frame: Int,
    source: IntRect,
    origin: Offset,
    scale: Float,
    position: IntOffset = source.topLeft,
) {
    val left = (origin.x + position.x * scale).roundToInt()
    val top = (origin.y + position.y * scale).roundToInt()
    val right = (origin.x + (position.x + source.width) * scale).roundToInt()
    val bottom = (origin.y + (position.y + source.height) * scale).roundToInt()
    drawImage(
        image,
        srcOffset = IntOffset(frame * wizardFrameWidth + source.left, source.top),
        srcSize = source.size,
        dstOffset = IntOffset(left, top),
        dstSize = IntSize(right - left, bottom - top),
        filterQuality = FilterQuality.None,
    )
}
