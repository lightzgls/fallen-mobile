package com.fallen.presentation.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Muted
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
internal fun StatsScreen(
    store: StatsStore,
    day: LocalDate,
    showDayFirst: Boolean = false,
    onBack: () -> Unit,
) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !dark
                it.statusBarColor = android.graphics.Color.TRANSPARENT
            }
        }
        val model: StatsViewModel = viewModel(key = "today-stats") { StatsViewModel(store) }
        LaunchedEffect(day) { model.show(day) }
        Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding().testTag("statistics_screen")) {
            Header("Thống kê", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (showDayFirst) model.selectedDay?.let { DayDetails(it, day, model) }
                StatsOverview(model, day)
                if (!showDayFirst) model.selectedDay?.let { DayDetails(it, day, model) }
            }
        }
    }
}

@Composable
private fun StatsOverview(model: StatsViewModel, today: LocalDate) {
    FallenCard {
    Text("Từ từng ghi nhớ · 7 ngày", style = MaterialTheme.typography.titleMedium)
    StatsSection(model.chart, "biểu đồ", model::loadChart) { chart ->
        if (chart.isEmpty()) {
            Text("Chưa có số liệu ghi nhớ.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        } else LearnedChart(chart)
    }
    }
    FallenCard {
    Text("Hoạt động trong 365 ngày", style = MaterialTheme.typography.titleMedium)
    Text(
        "${today.minusDays(364).format(fullDay)} – ${today.format(fullDay)} · UTC+7",
        style = MaterialTheme.typography.bodySmall,
    )
    StatsSection(model.heatmap, "lịch hoạt động", model::loadHeatmap) { days ->
        if (days.isEmpty()) Text("Chưa có lịch hoạt động.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        else ActivityHeatmap(days, model.selectedDay, model::selectDay)
    }
    }
}

@Composable
private fun LearnedChart(days: List<ChartDay>) {
    val ceiling = days.maxOf { it.learnedCount }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEach { day ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(day.learnedCount.toString(), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.height(64.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth(0.58f)
                            .height((64f * day.learnedCount / ceiling).dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
                    )
                }
                Text(day.date.format(shortDay), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ActivityHeatmap(days: List<HeatmapDay>, active: LocalDate?, select: (LocalDate) -> Unit) {
    val weeks = remember(days) {
        val blanks = List<HeatmapDay?>(days.first().date.dayOfWeek.value - 1) { null }
        (blanks + days).chunked(7)
    }
    val scrollState = rememberLazyListState(initialFirstVisibleItemIndex = weeks.lastIndex)
    LaunchedEffect(active, weeks) {
        val index = weeks.indexOfFirst { week -> week.any { it?.date == active } }
        if (index >= 0 && scrollState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            scrollState.scrollToItem(index)
        }
    }
    LazyRow(Modifier.fillMaxWidth(), state = scrollState) {
        items(weeks) { week ->
            Column {
                week.forEach { day ->
                    if (day == null) Box(Modifier.size(20.dp))
                    else HeatmapTile(day, day.date == active) { select(day.date) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("0", "1–4", "5–9", "10–19", "20+").forEachIndexed { level, label ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(9.dp).background(heatmapColor(level), tileShape))
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun HeatmapTile(day: HeatmapDay, active: Boolean, onClick: () -> Unit) {
    val level = when (day.totalCount) {
        0 -> 0
        in 1..4 -> 1
        in 5..9 -> 2
        in 10..19 -> 3
        else -> 4
    }
    val outline = if (active) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, tileShape)
    } else Modifier
    Box(
        Modifier.size(20.dp).padding(2.dp).clip(tileShape).background(heatmapColor(level))
            .then(outline).clickable(onClick = onClick)
            .semantics {
                selected = active
                contentDescription = "${day.date.format(fullDay)}, ${day.totalCount} hoạt động"
            },
    )
}

@Composable
private fun heatmapColor(level: Int) = lerp(
    MaterialTheme.colorScheme.surfaceVariant,
    MaterialTheme.colorScheme.primary,
    level / 4f,
)

@Composable
private fun DayDetails(day: LocalDate, today: LocalDate, model: StatsViewModel) {
    var choosingDate by remember(day) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ model.selectDay(day.minusDays(1)) }, enabled = day > today.minusDays(364)) { Text("‹ Ngày trước") }
        Text(day.format(shortDay), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton({ model.selectDay(day.plusDays(1)) }, enabled = day < today) { Text("Ngày sau ›") }
    }
    OutlinedButton(
        onClick = { choosingDate = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("statistics_choose_date"),
    ) { Text("Chọn ngày") }
    if (choosingDate) {
        val minDay = today.minusDays(364)
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return date in minDay..today
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { choosingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        model.selectDay(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    choosingDate = false
                }) { Text("Chọn") }
            },
            dismissButton = { TextButton(onClick = { choosingDate = false }) { Text("Hủy") } },
        ) { DatePicker(state = datePickerState) }
    }
    FallenCard {
            Text(day.format(fullDay), style = MaterialTheme.typography.titleMedium)
            StatsSection(model.dayActivity, "chi tiết ngày", { model.selectDay(day) }) { activity ->
                if (activity == null || activity.total == 0) {
                    Text("Không có hoạt động trong ngày này.")
                } else {
                    Text("${activity.total} hoạt động")
                    Text("Sinh tồn từ vựng: ${activity.survival} câu được chấm")
                    Text("Thẻ từ: ${activity.flashcards} đánh giá")
                    Text("Ôn SRS: ${activity.reviews} đánh giá")
                    Text("Nối nghĩa: ${activity.matches} câu được chấm")
                    Text("Nghe điền từ: ${activity.listens} câu được chấm")
                }
            }
    }
}

@Composable
private fun <T> StatsSection(state: StatsLoad<T>, label: String, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        StatsLoad.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        StatsLoad.Failed -> ErrorText("Chưa tải được $label.", retry)
        is StatsLoad.Ready -> content(state.value)
    }
}

private val tileShape = RoundedCornerShape(3.dp)
private val shortDay = DateTimeFormatter.ofPattern("dd/MM")
private val fullDay = DateTimeFormatter.ofPattern("dd/MM/yyyy")
