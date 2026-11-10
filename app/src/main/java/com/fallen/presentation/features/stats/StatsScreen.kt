package com.fallen.presentation.features.stats

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.store.FirebaseLearningStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun StatsScreen(learning: FirebaseLearningStore, onBack: () -> Unit) {
    val model: StatsViewModel = viewModel { StatsViewModel(StatsStore(learning)) }
    LaunchedEffect(Unit) { model.refresh() }
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onBack) { Text("‹ Quay lại") }
                Text("Thống kê học tập", style = MaterialTheme.typography.titleLarge)
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StatsSection(model.overview, "tổng quan", model::refresh) { overview ->
                    val today = (model.heatmap as? StatsLoad.Ready)?.value?.lastOrNull()?.totalCount
                    Overview(overview, today)
                    StatsDetails(model, overview.asOfDay)
                }
            }
        }
    }
}

@Composable
internal fun TodayStats(store: StatsStore, overview: StatsOverview) {
    val model: StatsViewModel = viewModel(key = "today-stats") { StatsViewModel(store) }
    LaunchedEffect(overview) { model.show(overview) }
    StatsDetails(model, overview.asOfDay)
}

@Composable
private fun StatsDetails(model: StatsViewModel, today: LocalDate) {
    Text("Từ từng ghi nhớ · 7 ngày", style = MaterialTheme.typography.titleMedium)
    StatsSection(model.chart, "biểu đồ", model::loadChart) { chart ->
        if (chart.isEmpty()) Text("Chưa có số liệu ghi nhớ.") else LearnedChart(chart)
    }
    Text("Hoạt động trong 365 ngày", style = MaterialTheme.typography.titleMedium)
    Text(
        "${today.minusDays(364).format(fullDay)} – ${today.format(fullDay)} · UTC+7",
        style = MaterialTheme.typography.bodySmall,
    )
    StatsSection(model.heatmap, "lịch hoạt động", model::loadHeatmap) { days ->
        if (days.isEmpty()) Text("Chưa có lịch hoạt động.")
        else ActivityHeatmap(days, model.selectedDay, model::selectDay)
    }
    model.selectedDay?.let { day -> DayDetails(day, today, model) }
}

@Composable
private fun Overview(data: StatsOverview, todayCount: Int?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatNumber(data.learnedCount.toString(), "Từ từng ghi nhớ", Modifier.weight(1f))
        StatNumber("${data.studyStreak} ngày", "Chuỗi học hiện tại", Modifier.weight(1f))
        StatNumber(todayCount?.toString() ?: "—", "Hoạt động hôm nay", Modifier.weight(1f))
    }
}

@Composable
private fun StatNumber(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall)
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ model.selectDay(day.minusDays(1)) }, enabled = day > today.minusDays(364)) { Text("‹ Ngày trước") }
        Text(day.format(shortDay), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton({ model.selectDay(day.plusDays(1)) }, enabled = day < today) { Text("Ngày sau ›") }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(day.format(fullDay), style = MaterialTheme.typography.titleMedium)
            StatsSection(model.dayActivity, "chi tiết ngày", { model.selectDay(day) }) { activity ->
                if (activity == null || activity.total == 0) {
                    Text("Không có hoạt động trong ngày này.")
                } else {
                    Text("${activity.total} hoạt động")
                    Text("Thẻ từ: ${activity.flashcards} đánh giá")
                    Text("Ôn SRS: ${activity.reviews} đánh giá")
                    Text("Nối nghĩa: ${activity.matches} câu được chấm")
                    Text("Nghe điền từ: ${activity.listens} câu được chấm")
                }
            }
        }
    }
}

@Composable
private fun <T> StatsSection(state: StatsLoad<T>, label: String, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        StatsLoad.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        StatsLoad.Failed -> {
            Text("Chưa tải được $label.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(retry) { Text("Thử lại") }
        }
        is StatsLoad.Ready -> content(state.value)
    }
}

private val tileShape = RoundedCornerShape(3.dp)
private val shortDay = DateTimeFormatter.ofPattern("dd/MM")
private val fullDay = DateTimeFormatter.ofPattern("dd/MM/yyyy")
