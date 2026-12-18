package com.fallen.presentation.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.White
import com.fallen.presentation.features.learning.LearningPage

private const val traceDuration = 536
private val traceEase = CubicBezierEasing(.22f, .65f, .28f, 1f)

private enum class DockIcon { HOME, TOPICS, SEARCH, SAVED }
private data class DockTab(val page: LearningPage, val label: String, val testTag: String, val icon: DockIcon)

@Composable
internal fun LearningDock(page: LearningPage, explorePage: LearningPage, onSelect: (LearningPage) -> Unit) {
    val active = when (page) {
        LearningPage.DECKS, LearningPage.DECK -> explorePage
        LearningPage.DETAIL, LearningPage.SEARCH -> LearningPage.SEARCH
        LearningPage.SAVED, LearningPage.DUE -> LearningPage.SAVED
        else -> if (page == explorePage) explorePage else LearningPage.TODAY
    }
    val tabs = remember(explorePage) {
        val topics = explorePage != LearningPage.DECKS
        listOf(
            DockTab(LearningPage.TODAY, "Hôm nay", "nav_home", DockIcon.HOME),
            DockTab(explorePage, if (topics) "Chủ đề" else "Bộ từ", if (topics) "nav_topics" else "nav_decks", DockIcon.TOPICS),
            DockTab(LearningPage.SEARCH, "Tra cứu", "nav_dictionary", DockIcon.SEARCH),
            DockTab(LearningPage.SAVED, "Đã lưu", "nav_vocabulary", DockIcon.SAVED),
        )
    }
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    var presented by remember { mutableStateOf(active) }
    val animation = remember(active, reduceMotion) {
        Animatable(if (presented == active || reduceMotion) traceDuration.toFloat() else 0f)
    }
    SideEffect { presented = active }
    LaunchedEffect(animation) {
        if (animation.value == 0f) {
            animation.animateTo(traceDuration.toFloat(), tween(traceDuration, easing = LinearEasing))
        }
    }
    val selectedShape = RoundedCornerShape(16.dp)
    val position = animateFloatAsState(
        tabs.indexOfFirst { it.page == active }.coerceAtLeast(0).toFloat(),
        animationSpec = if (reduceMotion) snap() else tween(210),
        label = "dock_position",
    )
    val highlight = Tint
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = White,
        border = BorderStroke(1.dp, Rule),
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min).padding(5.dp).drawBehind {
                val spacing = 3.dp.roundToPx().toFloat()
                val width = (size.width - spacing * (tabs.size - 1)) / tabs.size
                val index = if (layoutDirection == LayoutDirection.Rtl) tabs.lastIndex - position.value else position.value
                drawRoundRect(
                    highlight,
                    topLeft = Offset(index * (width + spacing), 0f),
                    size = Size(width.coerceAtLeast(0f), size.height),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                )
            },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            tabs.forEach { tab ->
                val selected = active == tab.page
                val color = if (selected) Primary else Muted
                Column(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 50.dp).clip(selectedShape)
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(tab.page) })
                        .testTag(tab.testTag).padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    DockGlyph(tab.icon, color, selected, animation)
                    Text(
                        tab.label,
                        color = color,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private class GlyphStroke(val path: Path, val fills: Boolean) {
    val measure = PathMeasure().apply { setPath(path, forceClosed = false) }
    val partial = Path()
}

@Composable
private fun DockGlyph(icon: DockIcon, color: Color, selected: Boolean, animation: Animatable<Float, *>) {
    Spacer(Modifier.size(21.dp).drawWithCache {
        val strokes = dockStrokes(icon)
        val outline = Stroke(if (selected) 2.5f else 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val zoom = size.minDimension / 24f
        onDrawBehind {
            val time = if (selected) animation.value else traceDuration.toFloat()
            scale(zoom, zoom, pivot = Offset.Zero) {
                val fill = ((time - 270f) / 180f).coerceIn(0f, 1f)
                if (selected && fill > 0f) {
                    strokes.forEach { if (it.fills) drawPath(it.path, color, alpha = .36f * fill) }
                }
                strokes.forEachIndexed { index, stroke ->
                    val fraction = traceEase.transform(((time - index * 42f) / 410f).coerceIn(0f, 1f))
                    if (fraction >= 1f) drawPath(stroke.path, color, style = outline)
                    else if (fraction > 0f) {
                        stroke.partial.rewind()
                        stroke.measure.getSegment(0f, stroke.measure.length * fraction, stroke.partial, startWithMoveTo = true)
                        drawPath(stroke.partial, color, style = outline)
                    }
                }
            }
        }
    })
}

private fun dockStrokes(icon: DockIcon): List<GlyphStroke> {
    fun line(vararg coordinates: Int, closed: Boolean = false): GlyphStroke = GlyphStroke(Path().apply {
        moveTo(coordinates[0].toFloat(), coordinates[1].toFloat())
        for (index in 2 until coordinates.size step 2) {
            lineTo(coordinates[index].toFloat(), coordinates[index + 1].toFloat())
        }
        if (closed) close()
    }, closed)
    return when (icon) {
        DockIcon.HOME -> listOf(line(3, 10, 12, 3, 21, 10), line(5, 9, 5, 21, 10, 21, 10, 14, 14, 14, 14, 21, 19, 21, 19, 9))
        DockIcon.TOPICS -> listOf(4 to 4, 14 to 4, 4 to 14, 14 to 14).map { (x, y) ->
            line(x, y, x + 6, y, x + 6, y + 6, x, y + 6, closed = true)
        }
        DockIcon.SEARCH -> listOf(GlyphStroke(Path().apply { addOval(Rect(3.5f, 3.5f, 17.5f, 17.5f)) }, true), line(16, 16, 21, 21))
        DockIcon.SAVED -> listOf(line(6, 3, 18, 3, 18, 21, 12, 17, 6, 21, closed = true))
    }
}
