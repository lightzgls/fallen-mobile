package com.fallen.presentation.features.games

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun BossSceneLeaves(modifier: Modifier, color: Color, progress: () -> Float) {
    Canvas(modifier) {
        val step = progress()
        val intensity = sin(PI.toFloat() * step).coerceAtLeast(0f)
        val center = Offset(size.width * .73f, size.height * .56f)
        val reach = size.height * (.13f + .47f * step)
        drawOval(
            color.copy(alpha = intensity * .68f),
            center - Offset(reach, reach * .44f), Size(2f * reach, reach * .88f),
            style = Stroke((1.6f + 1.4f * intensity).dp.toPx()),
        )
        repeat(10) { index ->
            val angle = index * 2.4f + step * 3f
            val point = center + Offset(cos(angle), sin(angle) * .62f) * reach
            val width = (4 + index % 3).dp.toPx()
            rotate(angle * 57.3f, point) {
                drawOval(
                    color.copy(alpha = intensity * (.54f + (index % 3) * .15f)),
                    point - Offset(width / 2f, width), Size(width, 2f * width),
                )
            }
        }
    }
}

internal fun DrawScope.drawBossEnergyTether(turn: SurvivalTurn, time: Float, boss: Offset, hero: Offset, tether: Path) {
    if (turn.guarded || time < turn.releaseMs || time >= turn.settleMs) return
    val connect = segment(time, turn.releaseMs, turn.impactMs.toFloat())
    val fade = 1f - segment(time, turn.recoverMs.toFloat(), turn.settleMs.toFloat())
    val end = boss + (hero - boss) * connect
    val pulse = sin(time / 34f)
    val violet = Color(0xFFCAA0FC)
    val mint = Color(0xFFEAFBEA)
    tether.rewind()
    tether.moveTo(boss.x, boss.y)
    tether.quadraticTo((end.x + boss.x) / 2f, (end.y + boss.y) / 2f - (10f + pulse * 7f).dp.toPx(), end.x, end.y)
    drawPath(tether, violet.copy(alpha = fade * .30f), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
    drawPath(tether, mint.copy(alpha = fade * .8f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    drawCircle(violet.copy(alpha = fade * .65f), 8.dp.toPx(), end, style = Stroke(2.dp.toPx()))
    repeat(turn.feedback.energyLost) { index ->
        val step = segment(time, turn.impactMs + index * 52f, turn.settleMs.toFloat())
        if (step > 0f) {
            val arc = Offset(0f, -16.dp.toPx() * sin(PI.toFloat() * step))
            val orb = hero + (boss - hero) * step + arc
            drawCircle(violet.copy(alpha = fade), 6.dp.toPx(), orb)
            drawCircle(mint.copy(alpha = fade), 3.dp.toPx(), orb)
        }
    }
}
