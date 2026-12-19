package com.fallen.presentation.features.survival

import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.SurvivalAction
import kotlin.math.roundToInt

internal data class ImpactLabels(
    val damage: TextLayoutResult?,
    val shield: TextLayoutResult?,
    val heal: TextLayoutResult?,
    val announcement: String?,
)
internal val damageLabelStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)
internal val shieldDamageLabelStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)

internal fun DrawScope.drawUltimateExplosion(clip: SurvivalClip, feet: Offset, frame: Int) {
    val tint = if (frame < 6) .19f + frame * .029f else .24f
    drawRect(Color(0xFF4B132D).copy(alpha = tint))
    val scale = minOf(1f, feet.y * 384f / (size.width * ultimateSprite.baseY))
    drawSprite(clip, ultimateSprite, feet - Offset(size.width * .01f, 0f), frame, actorScale = scale)
}

internal fun DrawScope.drawChargeMarker(feet: Offset) {
    val ring = Size(size.height * .54f, size.height * .10f)
    val topLeft = feet - Offset(ring.width / 2f, ring.height * .46f)
    val amber = Color(0xFFFFCB82)
    drawOval(amber.copy(alpha = .22f), topLeft, ring)
    drawOval(Color(0xFF461D15), topLeft, ring, style = Stroke(size.height * .017f))
    drawOval(amber, topLeft, ring, style = Stroke(size.height * .007f))
}

internal fun DrawScope.drawEliteMarker(feet: Offset) {
    val marker = Size(size.height * .18f, size.height * .04f)
    val position = feet - Offset(marker.width / 2f, marker.height * .3f)
    drawOval(Color(0xFF422A27), position, marker, style = Stroke(size.height * .011f))
    drawOval(Color(0xFFFAA84A), position, marker, style = Stroke(size.height * .005f))
}

internal fun wormAttackProgress(relative: Int, beat: SurvivalBeat): Float {
    val release = (beat.impact * .6f).toInt().coerceAtLeast(1)
    val releaseFrame = 11f / 16f
    if (relative < release) return releaseFrame * relative / release
    return releaseFrame + (1f - releaseFrame) * (relative - release) / (beat.duration - release).coerceAtLeast(1)
}

internal fun frame(clip: SurvivalClip, sprite: Sprite, actor: ActorArt, idleFrame: Int, progress: Float, contact: Float): Int {
    val count = clip.image.width / sprite.width
    if (clip === actor.idle) return idleFrame % count
    val phase = if (clip === actor.hit) contact else progress
    return (phase * count).toInt().coerceIn(0, count - 1)
}

internal fun DrawScope.drawSprite(
    clip: SurvivalClip, sprite: Sprite, feet: Offset, frame: Int, color: ColorFilter? = null, actorScale: Float = 1f,
) {
    val factor = size.width / 384f * sprite.scale * actorScale
    val width = (sprite.width * factor).roundToInt()
    val height = (sprite.height * factor).roundToInt()
    val left = (feet.x - width / 2f).roundToInt()
    val top = (feet.y - sprite.baseY * factor).roundToInt()
    val bounds = clip.bounds
    scale(width.toFloat() / sprite.width, height.toFloat() / sprite.height, pivot = Offset(left.toFloat(), top.toFloat())) {
        drawImage(
            clip.image,
            srcOffset = IntOffset(frame * sprite.width + bounds.left, bounds.top),
            srcSize = bounds.size,
            dstOffset = IntOffset(left + bounds.left, top + bounds.top),
            dstSize = bounds.size,
            colorFilter = color,
            filterQuality = FilterQuality.None,
        )
    }
}

internal fun DrawScope.drawBeat(
    beat: SurvivalBeat,
    time: Int,
    hero: Offset,
    enemy: Offset,
    fireBall: FireBallArt?,
    healingLabel: TextLayoutResult?,
    answerCast: SurvivalAnswerCast?,
) {
    val heroCenter = hero - Offset(0f, size.height * .24f)
    val enemyCenter = enemy - Offset(0f, size.height * .13f)
    val relative = time - beat.startsAt
    val answerGuard = answerCast?.action == SurvivalAction.GUARD
    val shieldCenter = heroCenter + Offset(size.width * .072f, 0f)
    if (beat.guarded && !answerGuard) {
        val color = Color(0xFF9DE8FF)
        val radius = size.height * .19f
        drawCircle(color.copy(alpha = .22f), radius, heroCenter)
        drawCircle(color.copy(alpha = .87f), radius, heroCenter, style = Stroke(size.height * .012f))
    }
    if (answerCast != null && time >= answerCast.releaseAt) {
        drawAnswerSpell(answerCast, time, wizardBookOffset(size.width, size.height), enemyCenter, shieldCenter)
    }
    val flames = fireBall?.takeIf { beat.kind == SurvivalBeatKind.ENEMY_ATTACK }
    val projectile = when (beat.kind) {
        SurvivalBeatKind.HERO_ATTACK -> if (answerCast == null) Triple(heroCenter, enemyCenter, Color(0xFFC4B5FD)) else null
        SurvivalBeatKind.COUNTER -> Triple(heroCenter, enemyCenter, Color(0xFFC4B5FD))
        SurvivalBeatKind.ENEMY_ATTACK -> Triple(enemyCenter, if (answerGuard) shieldCenter else heroCenter, Color(0xFFFFC190))
        else -> null
    }
    if (projectile != null) {
        val (from, to, color) = projectile
        val launch = (beat.impact * .6f).toInt()
        if (relative in launch until beat.impact) {
            val travel = (relative - launch).toFloat() / (beat.impact - launch)
            if (flames != null) {
                val mouth = from - Offset(size.width * .045f, 0f)
                val center = mouth + (to - mouth) * travel
                scale(-1f, 1f, center) { drawFireBallFrame(flames.move, center, travel) }
            } else {
                val center = from + (to - from) * travel
                drawLine(color.copy(alpha = .45f), center - (to - from) * .09f, center, size.height * .024f)
                drawCircle(color, size.height * .036f, center)
                drawCircle(Color.White, size.height * .014f, center)
            }
        } else if (flames != null && relative >= beat.impact) {
            val contact = (relative - beat.impact).toFloat() / (beat.duration - beat.impact)
            drawFireBallFrame(flames.explosion, to, contact)
        } else if (relative in beat.impact until beat.impact + 95) {
            val fade = 1f - (relative - beat.impact) / 95f
            drawCircle(color.copy(alpha = fade), size.height * (.14f - fade * .06f), to, style = Stroke(size.height * .013f))
        }
    }
    if (beat.kind == SurvivalBeatKind.ENEMY_INTENT) {
        drawEnemyIntent(beat.intent, heroCenter, enemyCenter, relative.toFloat() / beat.duration)
    } else if (beat.kind == SurvivalBeatKind.STATUS && time >= beat.hitsAt) {
        val progress = (time - beat.hitsAt).toFloat() / (beat.endsAt - beat.hitsAt)
        drawCircle(Color(0xFFFFAB6D).copy(alpha = 1f - progress), size.height * (.14f + progress * .12f), enemyCenter,
            style = Stroke(size.height * .013f))
    }
    if (time >= beat.hitsAt && healingLabel != null) {
        val rise = (time - beat.hitsAt).toFloat() / (beat.endsAt - beat.hitsAt)
        val healed = if (beat.enemyHealing > 0) enemyCenter else heroCenter
        if (beat.heroHealing > 0) drawEnemyIntent("REST", heroCenter, heroCenter, rise)
        drawImpactLabel(healingLabel, Color(0xFF96E1B2), healed - Offset(0f, size.height * (.20f + rise * .12f)))
    }
}

internal fun DrawScope.drawDamageLabels(beat: SurvivalBeat, time: Int, hero: Offset, enemy: Offset, labels: ImpactLabels) {
    val toHero = beat.kind == SurvivalBeatKind.ENEMY_ATTACK
    val feet = if (toHero) hero else enemy
    val headOffset = if (toHero) .24f else .13f
    val rise = (time - beat.hitsAt).toFloat() / (beat.damageLabelEndsAt - beat.hitsAt)
    val anchor = feet - Offset(0f, size.height * (headOffset + .19f + rise * .1f))
    labels.damage?.let { drawImpactLabel(it, Color(0xFFFFE7AE), anchor) }
    labels.shield?.let {
        val shieldAnchor = if (labels.damage == null) anchor else anchor + Offset(0f, size.height * .12f)
        drawImpactLabel(it, Color(0xFF9DE8FF), shieldAnchor)
    }
}

private fun DrawScope.drawFireBallFrame(clip: SurvivalClip, center: Offset, progress: Float) {
    val frames = clip.image.width / fireBallSprite.width
    val frame = (progress * frames).toInt().coerceIn(0, frames - 1)
    drawSprite(clip, fireBallSprite, center, frame)
}

private fun DrawScope.drawImpactLabel(
    label: TextLayoutResult,
    color: Color,
    anchor: Offset,
) {
    val position = anchor - Offset(label.size.width / 2f, 0f)
    drawText(label, color = Color(0xFF211723), topLeft = position + Offset(1.5f, 1.5f))
    drawText(label, color = color, topLeft = position)
}
