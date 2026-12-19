package com.fallen.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.White

@Composable
internal fun ReviewCards() {
    val line = Primary
    val paper = White
    Canvas(Modifier.size(64.dp, 48.dp)) {
        val u = size.width / 64
        val edge = Stroke(1.8f * u)
        val card = Size(31 * u, 38 * u)
        val radius = androidx.compose.ui.geometry.CornerRadius(5 * u)
        rotate(-14f) {
            drawRoundRect(line, Offset(6 * u, 2 * u), card, radius, style = edge)
            drawLine(line, Offset(12 * u, 13 * u), Offset(29 * u, 13 * u), 2 * u)
            drawLine(line, Offset(12 * u, 20 * u), Offset(24 * u, 20 * u), 2 * u)
        }
        rotate(12f) {
            val origin = Offset(26 * u, 5 * u)
            drawRoundRect(paper, origin, card, radius)
            drawRoundRect(line, origin, card, radius, style = edge)
            val star = Path().apply {
                moveTo(42 * u, 13 * u)
                lineTo(45 * u, 20 * u)
                lineTo(53 * u, 21 * u)
                lineTo(47 * u, 26 * u)
                lineTo(49 * u, 34 * u)
                lineTo(42 * u, 30 * u)
                lineTo(35 * u, 34 * u)
                lineTo(37 * u, 26 * u)
                lineTo(31 * u, 21 * u)
                lineTo(39 * u, 20 * u)
                close()
            }
            drawPath(star, androidx.compose.ui.graphics.Color(0xFFFFC449))
        }
    }
}
