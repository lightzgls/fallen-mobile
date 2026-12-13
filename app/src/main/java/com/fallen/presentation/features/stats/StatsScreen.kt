package com.fallen.presentation.features.stats

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.SurfaceLow
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.White
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
internal fun StatsScreen(
    store: StatsStore,
    day: LocalDate,
    showDayFirst: Boolean = false,
    onBack: () -> Unit,
) {
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val model: StatsViewModel = viewModel(key = "today-stats") { StatsViewModel(store) }
        LaunchedEffect(day) { model.show(day) }
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().testTag("statistics_screen")) {
                Header("Thống kê", onBack)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (showDayFirst) model.selectedDay?.let { DayDetails(it, day, model) }
                    StatsOverview(model, day)
                    if (!showDayFirst) model.selectedDay?.let { DayDetails(it, day, model) }
                }
            }
        }
    }
}

@Composable
private fun StatsOverview(model: StatsViewModel, today: LocalDate) {
    FallenCard {
        SectionHeading("Từ từng ghi nhớ · 7 ngày")
        StatsSection(model.chart, "biểu đồ", model::loadChart) { chart ->
            if (chart.isEmpty()) {
                EmptyState(
                    title = "Chưa có số liệu ghi nhớ",
                    subtitle = "Hoàn thành một lượt học để theo dõi xu hướng 7 ngày.",
                    icon = AppIcon.Stats,
                )
            } else {
                LearnedChart(chart, model.selectedDay, onSelectDay = model::selectDay)
            }
        }
    }
    FallenCard {
        SectionHeading("Hoạt động trong 365 ngày")
        Text(
            "${today.minusDays(364).format(fullDay)} – ${today.format(fullDay)} · UTC+7",
            color = Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        StatsSection(model.heatmap, "lịch hoạt động", model::loadHeatmap) { days ->
            if (days.isEmpty()) {
                EmptyState(
                    title = "Chưa có lịch hoạt động",
                    subtitle = "Lịch sử học và ôn tập hằng ngày sẽ hiển thị tại đây.",
                    icon = AppIcon.Stats,
                )
            } else {
                var choosingDay by rememberSaveable { mutableStateOf(false) }
                ActivityHeatmap(days, model.selectedDay, model::selectDay)
                TextButton(
                    onClick = { choosingDay = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stats_choose_day"),
                ) {
                    Text("Chọn ngày · ${(model.selectedDay ?: today).format(fullDay)}")
                }
                if (choosingDay) {
                    ActivityCalendar(days, model.selectedDay ?: today, onDismiss = { choosingDay = false }) {
                        choosingDay = false
                        model.selectDay(it)
                    }
                }
            }
        }
    }
}

@Composable
private fun LearnedChart(
    days: List<ChartDay>,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate) -> Unit,
) {
    val ceiling = days.maxOf { it.learnedCount }.coerceAtLeast(1)
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEach { day ->
            val isSelected = day.date == selectedDay
            val targetHeight = if (day.learnedCount == 0) 3.dp else (64f * day.learnedCount / ceiling).dp.coerceAtLeast(6.dp)
            val barHeight by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = if (reduceMotion) snap() else spring(),
                label = "stats_bar_${day.date}",
            )
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(if (isSelected) Tint.copy(alpha = 0.7f) else White)
                    .clickable(role = Role.Button, onClickLabel = "Xem ngày ${day.date.format(shortDay)}") {
                        onSelectDay(day.date)
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    day.learnedCount.toString(),
                    color = if (day.learnedCount > 0 || isSelected) Primary else Muted,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                )
                Box(Modifier.height(64.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.56f)
                            .height(barHeight)
                            .background(
                                color = if (day.learnedCount == 0) Rule else Primary,
                                shape = MaterialTheme.shapes.extraSmall,
                            ),
                    )
                }
                Text(
                    day.date.format(shortDay),
                    color = if (isSelected) Ink else Muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityHeatmap(days: List<HeatmapDay>, active: LocalDate?, select: (LocalDate) -> Unit) {
    val weeks = remember(days) {
        val blanks = List<HeatmapDay?>(days.first().date.dayOfWeek.value - 1) { null }
        (blanks + days).chunked(7)
    }
    val monthHeaders = remember(weeks) {
        var lastShownIndex = -3
        weeks.mapIndexed { index, week ->
            val firstOfMonth = week.firstOrNull { it != null && it.date.dayOfMonth == 1 }?.date
            val fallbackStart = if (index == 0) week.firstNotNullOfOrNull { it }?.date else null
            val target = firstOfMonth ?: fallbackStart
            if (target != null && index - lastShownIndex >= 2) {
                lastShownIndex = index
                "Th${target.monthValue}"
            } else null
        }
    }
    val scrollState = rememberLazyListState(initialFirstVisibleItemIndex = weeks.lastIndex.coerceAtLeast(0))
    LaunchedEffect(active, weeks) {
        val index = weeks.indexOfFirst { week -> week.any { it?.date == active } }
        if (index >= 0 && scrollState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            scrollState.scrollToItem(index)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.width(22.dp)) {
            Spacer(Modifier.height(20.dp))
            listOf("T2", "", "T4", "", "T6", "", "CN").forEach { label ->
                Box(Modifier.height(24.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (label.isNotEmpty()) {
                        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        LazyRow(
            Modifier.weight(1f),
            state = scrollState,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(weeks) { weekIndex, week ->
                Column {
                    Box(Modifier.width(24.dp).height(20.dp), contentAlignment = Alignment.CenterStart) {
                        monthHeaders[weekIndex]?.let { label ->
                            Text(
                                label,
                                color = Muted,
                                style = MaterialTheme.typography.labelSmall,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true),
                            )
                        }
                    }
                    week.forEach { day ->
                        if (day == null) Box(Modifier.size(24.dp))
                        else HeatmapTile(day, day.date == active) { select(day.date) }
                    }
                }
            }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Ít", color = Muted, style = MaterialTheme.typography.labelSmall)
        listOf("0", "1–4", "5–9", "10–19", "20+").forEachIndexed { level, label ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .size(11.dp)
                        .background(heatmapColor(level), tileShape)
                        .then(if (level == 0) Modifier.border(0.75.dp, Rule, tileShape) else Modifier),
                )
                Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        Text("Nhiều", color = Muted, style = MaterialTheme.typography.labelSmall)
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
    val border = when {
        active -> Modifier.border(2.dp, Ink, tileShape)
        level == 0 -> Modifier.border(0.75.dp, Rule.copy(alpha = 0.6f), tileShape)
        else -> Modifier
    }
    Box(
        Modifier
            .size(24.dp)
            .padding(2.dp)
            .clip(tileShape)
            .background(heatmapColor(level))
            .then(border)
            .clickable(onClick = onClick)
            .semantics {
                selected = active
                contentDescription = "${day.date.format(fullDay)}, ${day.totalCount} hoạt động"
            },
    )
}

@Composable
private fun heatmapColor(level: Int) = lerp(
    MaterialTheme.colorScheme.surfaceContainerHigh,
    MaterialTheme.colorScheme.primary,
    when (level) {
        0 -> 0f
        1 -> 0.28f
        2 -> 0.52f
        3 -> 0.76f
        else -> 1f
    },
)

@Composable
private fun DayDetails(day: LocalDate, today: LocalDate, model: StatsViewModel) {
    val minDay = today.minusDays(364)
    val heatmapCounts = remember(model.heatmap) {
        (model.heatmap as? StatsLoad.Ready)?.value?.associate { it.date to it.totalCount }.orEmpty()
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { model.selectDay(day.minusDays(1)) },
                enabled = day > minDay,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("‹ Ngày trước")
            }
            Text(
                day.format(shortDay),
                Modifier.weight(1f),
                color = Ink,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = { model.selectDay(day.plusDays(1)) },
                enabled = day < today,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Ngày sau ›")
            }
        }
        WeekDayStrip(
            selectedDay = day,
            minDay = minDay,
            maxDay = today,
            counts = heatmapCounts,
            onSelect = model::selectDay,
        )
        FallenCard {
            val readyActivity = (model.dayActivity as? StatsLoad.Ready)?.value
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(day.format(fullDay), color = Ink, style = MaterialTheme.typography.titleMedium)
                if (readyActivity != null) {
                    StatusPill(
                        label = "${readyActivity.total} hoạt động",
                        tone = if (readyActivity.total > 0) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                    )
                }
            }
            StatsSection(model.dayActivity, "chi tiết ngày", { model.selectDay(day) }) { activity ->
                if (activity == null || activity.total == 0) {
                    StatusBanner(
                        message = "Không có hoạt động trong ngày này.",
                        tone = StatusTone.NEUTRAL,
                        icon = AppIcon.Info,
                    )
                } else {
                    val total = activity.total.coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActivityBreakdownRow("Sinh tồn từ vựng", "${activity.survival} câu được chấm", activity.survival, total)
                        ActivityBreakdownRow("Thẻ từ", "${activity.flashcards} đánh giá", activity.flashcards, total)
                        ActivityBreakdownRow("Ôn SRS", "${activity.reviews} đánh giá", activity.reviews, total)
                        ActivityBreakdownRow("Nối nghĩa", "${activity.matches} câu được chấm", activity.matches, total)
                        ActivityBreakdownRow("Nghe điền từ", "${activity.listens} câu được chấm", activity.listens, total)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekDayStrip(
    selectedDay: LocalDate,
    minDay: LocalDate,
    maxDay: LocalDate,
    counts: Map<LocalDate, Int>,
    onSelect: (LocalDate) -> Unit,
) {
    val monday = remember(selectedDay) {
        selectedDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val labels = remember { listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN") }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("stats_week_strip"),
        shape = MaterialTheme.shapes.large,
        color = White,
        border = BorderStroke(1.dp, Rule),
    ) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (offset in 0..6) {
                val date = monday.plusDays(offset.toLong())
                val inRange = !date.isBefore(minDay) && !date.isAfter(maxDay)
                val isSelected = date == selectedDay
                val count = counts[date] ?: 0
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(if (isSelected) Tint else SurfaceLow.copy(alpha = 0.5f))
                        .then(if (isSelected) Modifier.border(1.dp, Primary, MaterialTheme.shapes.small) else Modifier)
                        .alpha(if (inRange) 1f else 0.35f)
                        .selectable(
                            selected = isSelected,
                            enabled = inRange,
                            role = Role.Tab,
                            onClick = { onSelect(date) },
                        )
                        .semantics {
                            contentDescription = "Chọn tuần ${date.format(fullDay)}"
                        }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        labels[offset],
                        color = if (isSelected) Primary else Muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        date.dayOfMonth.toString(),
                        color = if (isSelected) Primary else Ink,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (count > 0) Primary else Muted.copy(alpha = 0f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityBreakdownRow(
    label: String,
    valueText: String,
    count: Int,
    total: Int,
) {
    val mutedColor = Muted
    val inkColor = Ink
    val ratio = (count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = mutedColor)) { append("$label: ") }
                withStyle(SpanStyle(color = inkColor, fontWeight = FontWeight.SemiBold)) { append(valueText) }
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(SurfaceLow),
        ) {
            if (ratio > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Primary),
                )
            }
        }
    }
}

@Composable
private fun <T> StatsSection(state: StatsLoad<T>, label: String, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        StatsLoad.Loading -> LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().clip(CircleShape),
            color = Primary,
            trackColor = Rule,
        )
        StatsLoad.Failed -> ErrorText("Chưa tải được $label.", retry)
        is StatsLoad.Ready -> content(state.value)
    }
}

private val tileShape = RoundedCornerShape(5.dp)
private val shortDay = DateTimeFormatter.ofPattern("dd/MM")
private val fullDay = DateTimeFormatter.ofPattern("dd/MM/yyyy")
