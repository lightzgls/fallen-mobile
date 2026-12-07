package com.fallen.presentation.features.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.presentation.components.*
import com.fallen.presentation.features.games.SurvivalV4Title
import com.fallen.presentation.features.stats.ChartDay
import com.fallen.presentation.features.stats.StatsStore
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import com.fallen.data.store.SQLiteLocalLearningStore

@Composable
internal fun GuestTodayDashboard(store: SQLiteLocalLearningStore, onReview: () -> Unit, onExplore: () -> Unit, onMatch: () -> Unit, onListen: () -> Unit) {
    var remembered by remember(store) { mutableStateOf<Map<String, String>?>(null) }
    var due by remember(store) { mutableIntStateOf(0) }
    var failed by remember(store) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
    LaunchedEffect(store, retry) {
        try { remembered = store.rememberedHistory(); due = store.due().items.size; failed = false }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    val history = remembered?.let { words ->
        generateSequence(minOf(today.withDayOfMonth(1), today.minusDays(7))) { it.plusDays(1) }
            .takeWhile { it <= today }.map { date -> ChartDay(date, words.values.count { it <= date.toString() }) }.toList()
    }
    VocabularyGrowth(today, remembered?.size ?: 0, history, failed, { retry++ }, null)
    ReviewAction(due, remembered?.size ?: 0, onReview, onExplore)
    PracticeActions(onMatch, onListen)
}

internal data class Dashboard(val date: LocalDate, val due: Int, val remembered: Int)

internal class TodayStore(private val callable: LearningCallable) {
    val stats = StatsStore(callable)

    suspend fun load(): Dashboard {
        val response = callable.call("getDashboard", emptyMap())
        return Dashboard(
            date = LocalDate.parse(response["asOfDay"] as? String ?: throw LearningException("INVALID_RESPONSE")),
            due = response.number("dueCount"),
            remembered = response.number("learnedCount"),
        )
    }

    suspend fun growth(date: LocalDate): List<ChartDay> =
        stats.chart(date, minOf(date.withDayOfMonth(1), date.minusDays(7)))

    private fun Map<String, Any?>.number(field: String) =
        (get(field) as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
}

@Composable
internal fun TodayDashboard(
    store: TodayStore,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    onMatch: () -> Unit,
    onListen: () -> Unit,
    onStatistics: (LocalDate) -> Unit,
    localDue: Int? = null,
) {
    var data by remember(store) { mutableStateOf<Dashboard?>(null) }
    var error by remember(store) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var history by remember(store) { mutableStateOf<List<ChartDay>?>(null) }
    var historyError by remember(store) { mutableStateOf(false) }
    var historyRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, retry) {
        error = false
        try {
            data = store.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }
    val dashboard = data
    LaunchedEffect(store, dashboard?.date, historyRetry) {
        val date = dashboard?.date ?: return@LaunchedEffect
        historyError = false
        try {
            history = store.growth(date)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            historyError = true
        }
    }
    when {
        dashboard != null -> {
            VocabularyGrowth(
                dashboard.date, dashboard.remembered, history, historyError,
                onRetry = { historyRetry++ }, onStatistics = { onStatistics(dashboard.date) },
            )
            ReviewAction(localDue ?: dashboard.due, dashboard.remembered, onReview, onExplore)
            PracticeActions(onMatch, onListen)
        }
        error -> {
            Text("Chưa tải được dữ liệu hôm nay.", color = MaterialTheme.colorScheme.error)
            OutlinedButton({ retry++ }) { Text("Thử lại") }
            PracticeActions(onMatch, onListen)
        }
        else -> LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReviewAction(due: Int, learned: Int, onReview: () -> Unit, onExplore: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = Tint) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bước tiếp theo", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(when { due > 0 -> "$due từ đến lúc ôn"; learned == 0 -> "Bắt đầu học từ mới"; else -> "Hôm nay đã ôn xong" }, color = Ink,
                style = MaterialTheme.typography.titleMedium)
            Text(if (due > 0) "Gặp lại những từ bạn đã học." else "Chọn một chủ đề để học thêm.",
                color = Muted, style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = if (due > 0) onReview else onExplore,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).testTag("home_next_action"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = OnPrimary),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(if (due > 0) "Ôn $due từ" else "Học thêm từ", modifier = Modifier.weight(1f))
                FallenIcon(AppIcon.Next, Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun PracticeActions(onMatch: () -> Unit, onListen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Đổi cách luyện tập", color = Ink, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PracticeCard("Nối nghĩa", "Ghép từ với nghĩa", AppIcon.Match,
                Modifier.weight(1f).fillMaxHeight().testTag("home_match"), onMatch)
            PracticeCard("Nghe điền từ", "Nghe và viết lại", AppIcon.Listen,
                Modifier.weight(1f).fillMaxHeight().testTag("home_listen"), onListen)
        }
    }
}

@Composable
private fun PracticeCard(title: String, description: String, icon: AppIcon, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 168.dp), color = White,
        shape = RoundedCornerShape(19.dp), border = BorderStroke(1.dp, Rule)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(44.dp).background(Tint, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    FallenIcon(icon, Modifier.size(24.dp), tint = Primary)
                }
                FallenIcon(AppIcon.Next, Modifier.padding(top = 3.dp).size(18.dp), tint = Muted)
            }
            Spacer(Modifier.height(24.dp))
            Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(description, Modifier.padding(top = 5.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SurvivalV4Shortcut(onClick: () -> Unit) {
    OutlineButton(SurvivalV4Title, onClick = onClick)
}
