package com.fallen.presentation.features.stats

import com.fallen.presentation.components.lateLoading
import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.ReviewCards
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.fallen.domain.model.ChartDay
import com.fallen.domain.port.StatsRepository

@Composable
internal fun StatsScreen(
    store: StatsRepository,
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
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (showDayFirst) model.selectedDay?.let { DayDetails(it, model) }
                    StatsOverview(model, day)
                    if (!showDayFirst) model.selectedDay?.let { DayDetails(it, model) }
                    FallenCard {
                        SectionHeading("Từ đã học · 7 ngày")
                        StatsSection(model.chart, "biểu đồ", model::loadChart) { chart ->
                            if (chart.isEmpty()) Text(stringResource(R.string.chua_co_du_lieu)) else LearnedChart(chart, model.selectedDay, model::selectDay)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsOverview(model: StatsViewModel, today: LocalDate) {
    StatsSection(model.overview, "tổng quan", model::loadOverview) { data ->
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                ReviewCards()
                Text(data.learned.toString(), color = Ink, style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.tu_da_hoc), color = Muted)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                StreakIcon()
                Text("${data.streak} ngày", color = Ink, style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.chuoi_hoc), color = Muted)
            }
        }
    }
    StatsSection(model.heatmap, "lịch hoạt động", model::loadHeatmap) { days ->
        if (days.isEmpty()) {
            EmptyState(title = "Chưa có hoạt động", icon = AppIcon.Stats)
        } else {
            ActivityCalendar(days, model.selectedDay ?: today, model::selectDay)
        }
    }
}

@Composable
private fun StreakIcon() {
    androidx.compose.foundation.Canvas(Modifier.size(48.dp)) {
        val u = size.width / 48
        val flame = androidx.compose.ui.graphics.Path().apply {
            moveTo(24*u, 46*u)
            cubicTo(1*u, 44*u, 6*u, 21*u, 14*u, 16*u)
            quadraticTo(13*u, 23*u, 19*u, 24*u)
            cubicTo(14*u, 12*u, 27*u, 10*u, 25*u, 1*u)
            cubicTo(31*u, 6*u, 35*u, 16*u, 32*u, 23*u)
            quadraticTo(37*u, 22*u, 37*u, 16*u)
            cubicTo(46*u, 29*u, 40*u, 46*u, 24*u, 46*u)
        }
        drawPath(flame, androidx.compose.ui.graphics.Color(0xFFF6AB29))
        drawCircle(androidx.compose.ui.graphics.Color(0xFFFFE79D), 8*u, androidx.compose.ui.geometry.Offset(24*u, 36*u))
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

@Composable
internal fun heatmapColor(level: Int) = lerp(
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
private fun DayDetails(day: LocalDate, model: StatsViewModel) {
    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(day.format(fullDay), color = Ink, style = MaterialTheme.typography.titleLarge)
        StatsSection(model.dayActivity, "chi tiết ngày", { model.selectDay(day) }) { activity ->
            if (activity == null || activity.total == 0) {
                Text(stringResource(R.string.khong_co_hoat_dong_trong_ngay), color = Muted)
            } else {
                val games = activity.matches + activity.listens + activity.survival
                val max = maxOf(activity.flashcards, activity.reviews, games, 1)
                ActivityBar("Thẻ từ", activity.flashcards, max)
                ActivityBar("Ôn tập", activity.reviews, max)
                ActivityBar("Trò chơi", games, max)
                if (games > 0) {
                    var expanded by rememberSaveable(day) { mutableStateOf(false) }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Thu gọn" else "Chi tiết trò chơi")
                    }
                    if (expanded) {
                        ActivityBar("Nối nghĩa", activity.matches, max)
                        ActivityBar("Nghe", activity.listens, max)
                        ActivityBar("Sinh tồn", activity.survival, max)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityBar(label: String, count: Int, max: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.9f), color = Ink)
        Box(Modifier.weight(2f).height(10.dp).clip(CircleShape).background(Tint)) {
            Spacer(Modifier.fillMaxHeight().fillMaxWidth(count.toFloat() / max).background(Primary, CircleShape))
        }
        Text(count.toString(), color = Ink, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun <T> StatsSection(state: StatsLoad<T>, label: String, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        StatsLoad.Loading -> LinearProgressIndicator(
            modifier = Modifier.lateLoading().fillMaxWidth().clip(CircleShape),
            color = Primary,
            trackColor = Rule,
        )
        StatsLoad.Failed -> ErrorText("Chưa tải được $label.", retry)
        is StatsLoad.Ready -> content(state.value)
    }
}

private val shortDay = DateTimeFormatter.ofPattern("dd/MM")
private val fullDay = DateTimeFormatter.ofPattern("dd/MM/yyyy")
