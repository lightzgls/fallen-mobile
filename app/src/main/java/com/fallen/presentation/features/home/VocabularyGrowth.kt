package com.fallen.presentation.features.home

import com.fallen.presentation.components.lateLoading
import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.components.*
import com.fallen.domain.model.ChartDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.SurfaceLow

internal fun weeklyVocabularyIncrease(history: List<ChartDay>, today: LocalDate): Int? {
    val now = history.find { it.date == today } ?: return null
    val baseline = history.find { it.date == today.minusDays(7) } ?: return null
    return (now.learnedCount - baseline.learnedCount).coerceAtLeast(0)
}

@Composable
internal fun VocabularyGrowth(
    today: LocalDate,
    total: Int,
    history: List<ChartDay>?,
    failed: Boolean,
    onRetry: () -> Unit,
    onStatistics: (() -> Unit)?,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    val days = remember(history, today) {
        history?.filter { !it.date.isBefore(today.withDayOfMonth(1)) && !it.date.isAfter(today) }?.sortedBy { it.date }
    }
    val increase = history?.let { weeklyVocabularyIncrease(it, today) }
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    var expanded by rememberSaveable(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    Surface(
        modifier = modifier.fillMaxWidth().testTag("home_growth"),
        shape = MaterialTheme.shapes.large,
        color = White,
        border = BorderStroke(1.dp, Rule),
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .animateContentSize(if (reduceMotion) snap() else spring()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.von_tu_tich_luy),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            total.toString(),
                            color = Ink,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-1).sp,
                            ),
                        )
                        Text(
                            stringResource(R.string.tu_da_hoc_unit),
                            Modifier.padding(bottom = 6.dp),
                            color = Ink,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    when {
                        increase != null && increase > 0 -> StatusPill(
                            label = "+$increase từ trong 7 ngày qua",
                            tone = StatusTone.SUCCESS,
                            icon = AppIcon.Check,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Surface(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .testTag("home_growth_toggle")
                        .semantics { contentDescription = if (expanded) "Thu gọn biểu đồ" else "Xem biểu đồ theo ngày" },
                    shape = MaterialTheme.shapes.small,
                    color = SurfaceLow,
                    border = BorderStroke(1.dp, Rule),
                ) {
                    Column(
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VocabularySparkline(days = days, modifier = Modifier.size(width = 84.dp, height = 28.dp))
                        Text(
                            if (expanded) "Thu gọn ▴" else "Biểu đồ ▾",
                            color = Primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            if (onStatistics != null || (failed && !expanded)) {
                HorizontalDivider(color = Rule)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Tháng ${today.monthValue} · tổng $total từ",
                        Modifier.weight(1f),
                        color = Muted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (failed && !expanded) {
                        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.tai_lai_bieu_do), color = Primary, style = MaterialTheme.typography.labelLarge)
                        }
                    } else if (onStatistics != null) {
                        TextButton(onClick = onStatistics, modifier = Modifier.heightIn(min = 48.dp)) {
                            FallenIcon(AppIcon.Stats, Modifier.size(16.dp), tint = Primary)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.thong_ke), color = Primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (expanded) {
                if (onStatistics == null && !failed) {
                    HorizontalDivider(color = Rule)
                    Text("Tháng ${today.monthValue}", color = Muted, style = MaterialTheme.typography.labelMedium)
                }
                when {
                    failed -> StatusBanner(
                        message = "Chưa tải được biểu đồ tiến độ.",
                        tone = StatusTone.ERROR,
                        actionLabel = "Tải lại biểu đồ",
                        onAction = onRetry,
                    )
                    days == null -> Box(Modifier.fillMaxWidth().height(196.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.lateLoading().size(24.dp), color = Primary, strokeWidth = 2.dp)
                    }
                    days.isEmpty() -> EmptyState(
                        title = "Chưa có dữ liệu tháng này",
                        subtitle = "Học từ đầu tiên để xem tiến độ.",
                        icon = AppIcon.Stats,
                    )
                    else -> VocabularyLineChart(days, today)
                }
            }
        }
    }
}

@Composable
private fun VocabularySparkline(days: List<ChartDay>?, modifier: Modifier = Modifier) {
    val primary = Primary
    val surfaceColor = White
    val rule = Rule
    Canvas(modifier.testTag("home_growth_sparkline")) {
        if (days.isNullOrEmpty()) {
            val y = size.height * 0.65f
            drawLine(rule, Offset(2f, y), Offset(size.width - 2f, y), 2.dp.toPx(), cap = StrokeCap.Round)
            return@Canvas
        }
        val minCount = days.minOf { it.learnedCount }
        val maxCount = days.maxOf { it.learnedCount }
        val range = (maxCount - minCount).coerceAtLeast(1)
        val pad = 3.dp.toPx()
        val w = (size.width - pad * 2).coerceAtLeast(1f)
        val h = (size.height - pad * 2).coerceAtLeast(1f)
        fun pt(i: Int, count: Int): Offset {
            val x = if (days.size == 1) pad + w / 2f else pad + (i.toFloat() / days.lastIndex) * w
            val norm = if (maxCount == minCount) 0.5f else (count - minCount).toFloat() / range
            val y = pad + h - norm * h
            return Offset(x, y)
        }
        val line = Path().apply {
            days.forEachIndexed { index, day ->
                val p = pt(index, day.learnedCount)
                if (index == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
        }
        if (days.size > 1) {
            val area = Path().apply {
                addPath(line)
                lineTo(pt(days.lastIndex, days.last().learnedCount).x, size.height - pad)
                lineTo(pt(0, days.first().learnedCount).x, size.height - pad)
                close()
            }
            drawPath(
                area,
                Brush.verticalGradient(
                    colors = listOf(primary.copy(alpha = 0.22f), primary.copy(alpha = 0.02f)),
                    startY = pad,
                    endY = size.height - pad,
                ),
            )
            drawPath(line, primary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val lastPt = pt(days.lastIndex, days.last().learnedCount)
        drawCircle(surfaceColor, 3.8.dp.toPx(), lastPt)
        drawCircle(primary, 2.5.dp.toPx(), lastPt)
    }
}

@Composable
private fun VocabularyLineChart(days: List<ChartDay>, today: LocalDate) {
    var selectedDate by rememberSaveable(today.toString()) { mutableStateOf(today.toString()) }
    val selectedIndex = days.indexOfFirst { it.date.toString() == selectedDate }.takeIf { it >= 0 } ?: days.lastIndex
    val selected = days[selectedIndex]
    val primary = Primary
    val rule = Rule
    val muted = Muted
    val surfaceColor = White
    val tipBg = MaterialTheme.colorScheme.inverseSurface
    val tipContent = MaterialTheme.colorScheme.inverseOnSurface
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = muted)
    val tipStyle = MaterialTheme.typography.labelSmall.copy(color = tipContent, fontWeight = FontWeight.SemiBold)
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    val maximum = days.maxOf { it.learnedCount }.coerceAtLeast(3)
    val roughStep = maximum / 3.0
    val magnitude = 10.0.pow(floor(log10(roughStep)))
    val step = listOf(1, 2, 5, 10).first { it * magnitude >= roughStep } * magnitude
    val ceiling = (ceil(maximum / step) * step).toFloat()

    val density = LocalDensity.current
    val maxTickWidthPx = remember(ceiling, labelStyle, density) {
        measurer.measure(ceiling.roundToInt().toString(), labelStyle).size.width.toFloat()
    }
    val leftPx = with(density) { max(32.dp.toPx(), maxTickWidthPx + 10.dp.toPx()) }
    val rightInsetPx = with(density) { 18.dp.toPx() }

    val span = (days.last().date.toEpochDay() - days.first().date.toEpochDay()).coerceAtLeast(1)
    fun fraction(day: ChartDay) = if (days.size == 1) 0.5f else
        (day.date.toEpochDay() - days.first().date.toEpochDay()).toFloat() / span

    val targetFraction = fraction(selected)
    val targetRatio = (selected.learnedCount / ceiling).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = 700f),
        label = "growth_x",
    )
    val animatedRatio by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = 700f),
        label = "growth_y",
    )

    fun pickDayForX(widthPx: Int, pointerX: Float) {
        val rightPx = (widthPx - rightInsetPx).coerceAtLeast(leftPx + 1f)
        val chosen = days.minBy { abs((leftPx + fraction(it) * (rightPx - leftPx)) - pointerX) }
        selectedDate = chosen.date.toString()
    }

    val description = "${selected.date.format(chartDate)}, ${selected.learnedCount} từ đã học"
    Canvas(
        Modifier.fillMaxWidth().height(196.dp).testTag("home_growth_chart")
            .semantics {
                contentDescription = "Biểu đồ tổng số từ đã học. Kéo ngang hoặc chạm để xem từng ngày. $description"
                customActions = listOf(
                    CustomAccessibilityAction("Ngày trước") {
                        if (selectedIndex > 0) { selectedDate = days[selectedIndex - 1].date.toString(); true } else false
                    },
                    CustomAccessibilityAction("Ngày tiếp theo") {
                        if (selectedIndex < days.lastIndex) { selectedDate = days[selectedIndex + 1].date.toString(); true } else false
                    },
                )
            }
            .pointerInput(days, leftPx) {
                detectTapGestures { tap -> pickDayForX(size.width, tap.x) }
            }
            .pointerInput(days, leftPx) {
                detectHorizontalDragGestures(
                    onDragStart = { start -> pickDayForX(size.width, start.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        pickDayForX(size.width, change.position.x)
                    },
                )
            },
    ) {
        val right = (size.width - rightInsetPx).coerceAtLeast(leftPx + 1f)
        val top = 34.dp.toPx()
        val bottom = size.height - 28.dp.toPx()
        fun point(day: ChartDay) = Offset(leftPx + fraction(day) * (right - leftPx), bottom - day.learnedCount / ceiling * (bottom - top))
        fun drawAxisLabel(text: String, style: TextStyle, x: Float, y: Float, centered: Boolean = false) {
            val layout = measurer.measure(text, style)
            val labelX = if (centered) x - layout.size.width / 2f else x - layout.size.width
            drawText(layout, topLeft = Offset(labelX.coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)), y))
        }

        val ticks = (ceiling / step).roundToInt()
        (0..ticks).forEach { index ->
            val value = (step * index).roundToInt()
            val y = bottom - value / ceiling * (bottom - top)
            drawLine(rule, Offset(leftPx, y), Offset(right, y), 1.dp.toPx())
            val height = measurer.measure(value.toString(), labelStyle).size.height
            drawAxisLabel(value.toString(), labelStyle, leftPx - 7.dp.toPx(), y - height / 2f)
        }

        val line = Path().apply {
            days.forEachIndexed { index, day ->
                val p = point(day)
                if (index == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
        }
        if (days.size > 1) {
            val area = Path().apply {
                addPath(line)
                lineTo(point(days.last()).x, bottom)
                lineTo(point(days.first()).x, bottom)
                close()
            }
            drawPath(
                area,
                Brush.verticalGradient(
                    colors = listOf(primary.copy(alpha = 0.20f), primary.copy(alpha = 0.02f)),
                    startY = top,
                    endY = bottom,
                ),
            )
            drawPath(
                line,
                primary,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        val active = Offset(
            leftPx + animatedFraction * (right - leftPx),
            bottom - animatedRatio * (bottom - top),
        )
        drawLine(primary.copy(alpha = 0.28f), active, Offset(active.x, bottom), 1.5.dp.toPx())
        drawCircle(primary.copy(alpha = 0.16f), 9.dp.toPx(), active)
        drawCircle(surfaceColor, 5.5.dp.toPx(), active)
        drawCircle(primary, 4.dp.toPx(), active)

        // Thumb-safe floating Datatip pinned above the active point (Ch. 9 Datatips)
        val tipText = "${selected.learnedCount} từ · ${selected.date.format(shortChartDate)}"
        val tipLayout = measurer.measure(tipText, tipStyle)
        val padH = 8.dp.toPx()
        val padV = 4.dp.toPx()
        val tipW = tipLayout.size.width + padH * 2
        val tipH = tipLayout.size.height + padV * 2
        val tipX = (active.x - tipW / 2f).coerceIn(leftPx, (size.width - tipW).coerceAtLeast(leftPx))
        val tipY = (active.y - tipH - 10.dp.toPx()).coerceAtLeast(2.dp.toPx())
        drawRoundRect(
            color = tipBg,
            topLeft = Offset(tipX, tipY),
            size = Size(tipW, tipH),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )
        drawText(tipLayout, topLeft = Offset(tipX + padH, tipY + padV))

        val labelIndices = if (days.size < 5) days.indices.toList() else listOf(0, days.lastIndex / 3, days.lastIndex * 2 / 3, days.lastIndex)
        labelIndices.distinct().forEach { index ->
            drawAxisLabel(days[index].date.format(shortChartDate), labelStyle, point(days[index]).x, bottom + 8.dp.toPx(), centered = true)
        }
    }
    Text(
        "${if (selected.date == today) "Hôm nay" else selected.date.format(chartDate)} · tổng ${selected.learnedCount} từ đã học",
        color = Muted,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("home_growth_selection"),
    )
}

private val chartDate = DateTimeFormatter.ofPattern("d 'tháng' M", Locale.forLanguageTag("vi"))
private val shortChartDate = DateTimeFormatter.ofPattern("dd/MM")
