package com.fallen.presentation.features.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.components.*
import com.fallen.presentation.features.stats.ChartDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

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
) {
    val days = remember(history, today) {
        history?.filter { !it.date.isBefore(today.withDayOfMonth(1)) && !it.date.isAfter(today) }?.sortedBy { it.date }
    }
    val increase = history?.let { weeklyVocabularyIncrease(it, today) }
    Column(Modifier.fillMaxWidth().testTag("home_growth")) {
        Text(if (total == 0) "Vốn từ của bạn bắt đầu từ đây" else "Vốn từ của bạn đang lớn lên",
            color = Muted, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(total.toString(), color = Ink, fontSize = 56.sp, lineHeight = 64.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-2).sp)
            Text("từ đã học", Modifier.padding(bottom = 9.dp), color = Ink, style = MaterialTheme.typography.bodyLarge)
        }
        when {
            increase != null && increase > 0 -> Text("+$increase từ trong 7 ngày qua", color = Primary,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            total == 0 -> Text("Học từ đầu tiên để bắt đầu hành trình.", color = Muted,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tháng ${today.monthValue}", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
            if (onStatistics != null) TextButton(onClick = onStatistics) {
                FallenIcon(AppIcon.Stats, Modifier.size(16.dp), tint = Primary)
                Spacer(Modifier.width(6.dp))
                Text("Thống kê", color = Primary, style = MaterialTheme.typography.labelMedium)
            }
        }
        when {
            failed -> {
                Text("Chưa tải được biểu đồ tiến độ.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                TextButton(onRetry) { Text("Tải lại biểu đồ", color = Primary) }
            }
            days == null -> Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Primary, strokeWidth = 2.dp)
            }
            days.isEmpty() -> Text("Chưa có lịch sử học trong tháng này.", color = Muted,
                modifier = Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.bodyMedium)
            days.all { it.learnedCount == 0 } -> Text("Chưa có dữ liệu biểu đồ.", color = Muted,
                modifier = Modifier.testTag("home_growth_empty_chart"),
                style = MaterialTheme.typography.bodyMedium)
            else -> VocabularyLineChart(days, today)
        }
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
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodySmall.copy(color = muted, fontSize = 11.sp)
    val span = (days.last().date.toEpochDay() - days.first().date.toEpochDay()).coerceAtLeast(1)
    fun fraction(day: ChartDay) = if (days.size == 1) 1f else
        (day.date.toEpochDay() - days.first().date.toEpochDay()).toFloat() / span
    val description = "${selected.date.format(chartDate)}, ${selected.learnedCount} từ đã học"
    Canvas(
        Modifier.fillMaxWidth().height(172.dp).testTag("home_growth_chart")
            .semantics {
                contentDescription = "Biểu đồ tổng số từ đã học. $description"
                customActions = listOf(
                    CustomAccessibilityAction("Ngày trước") {
                        if (selectedIndex > 0) { selectedDate = days[selectedIndex - 1].date.toString(); true } else false
                    },
                    CustomAccessibilityAction("Ngày tiếp theo") {
                        if (selectedIndex < days.lastIndex) { selectedDate = days[selectedIndex + 1].date.toString(); true } else false
                    },
                )
            }
            .pointerInput(days) {
                detectTapGestures { tap ->
                    val left = 36.dp.toPx()
                    val right = size.width - 18.dp.toPx()
                    val chosen = days.minBy { abs((left + fraction(it) * (right - left)) - tap.x) }
                    selectedDate = chosen.date.toString()
                }
            },
    ) {
        val left = 36.dp.toPx()
        val right = size.width - 18.dp.toPx()
        val top = 12.dp.toPx()
        val bottom = size.height - 28.dp.toPx()
        val maximum = days.maxOf { it.learnedCount }.coerceAtLeast(3)
        val roughStep = maximum / 3.0
        val magnitude = 10.0.pow(floor(log10(roughStep)))
        val step = listOf(1, 2, 5, 10).first { it * magnitude >= roughStep } * magnitude
        val ceiling = (ceil(maximum / step) * step).toFloat()
        fun point(day: ChartDay) = Offset(left + fraction(day) * (right - left), bottom - day.learnedCount / ceiling * (bottom - top))
        fun label(text: String, x: Float, y: Float, centered: Boolean = false) {
            val layout = measurer.measure(text, labelStyle)
            val labelX = if (centered) x - layout.size.width / 2f else x - layout.size.width
            drawText(layout, topLeft = Offset(labelX.coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)), y))
        }
        val ticks = (ceiling / step).roundToInt()
        (0..ticks).forEach { index ->
            val value = (step * index).roundToInt()
            val y = bottom - value / ceiling * (bottom - top)
            drawLine(rule, Offset(left, y), Offset(right, y), 1.dp.toPx())
            val height = measurer.measure(value.toString(), labelStyle).size.height
            label(value.toString(), left - 7.dp.toPx(), y - height / 2f)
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
            drawPath(area, primary.copy(alpha = 0.045f))
            drawPath(line, primary, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        val active = point(selected)
        drawLine(primary.copy(alpha = 0.2f), active, Offset(active.x, bottom), 1.dp.toPx())
        drawCircle(primary.copy(alpha = 0.12f), 8.dp.toPx(), active)
        drawCircle(primary, 4.dp.toPx(), active)
        val labelIndices = if (days.size < 5) days.indices.toList() else listOf(0, days.lastIndex / 3, days.lastIndex * 2 / 3, days.lastIndex)
        labelIndices.distinct().forEach { index ->
            label(days[index].date.format(shortChartDate), point(days[index]).x, bottom + 9.dp.toPx(), centered = true)
        }
    }
    Text(
        "${if (selected.date == today) "Hôm nay" else selected.date.format(chartDate)} · tổng ${selected.learnedCount} từ đã học",
        color = Muted, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 10.dp).testTag("home_growth_selection"),
    )
}

private val chartDate = DateTimeFormatter.ofPattern("d 'tháng' M", Locale.forLanguageTag("vi"))
private val shortChartDate = DateTimeFormatter.ofPattern("dd/MM")
