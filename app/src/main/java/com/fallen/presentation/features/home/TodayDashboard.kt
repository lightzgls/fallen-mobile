package com.fallen.presentation.features.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.presentation.components.*
import com.fallen.presentation.features.stats.ChartDay
import com.fallen.presentation.features.stats.StatsStore
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

@Composable
internal fun GuestTodayDashboard(
    store: SQLiteLocalLearningStore,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    exploreLabel: String = "Chủ đề",
    practiceSlot: (@Composable () -> Unit)? = null,
    recommendedSlot: (@Composable (hasDueReviews: Boolean, compactUnavailable: Boolean) -> Unit)? = null,
    hasRecommendedSession: Boolean = false,
) {
    var remembered by remember(store) { mutableStateOf<Map<String, String>?>(null) }
    var due by remember(store) { mutableIntStateOf(0) }
    var failed by remember(store) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
    LaunchedEffect(store, retry) {
        try {
            remembered = store.rememberedHistory()
            due = store.due().items.size
            failed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val history = remembered?.let { words ->
        generateSequence(minOf(today.withDayOfMonth(1), today.minusDays(7))) { it.plusDays(1) }
            .takeWhile { it <= today }
            .map { date -> ChartDay(date, words.values.count { it <= date.toString() }) }
            .toList()
    }
    if (failed) {
        StatusBanner(
            message = "Chưa đọc được dữ liệu học trên thiết bị.",
            tone = StatusTone.ERROR,
            actionLabel = "Thử lại",
            onAction = { retry++ },
        )
    }
    VocabularyGrowth(today, remembered?.size ?: 0, history, failed, { retry++ }, null)
    TodayPrioritizedActions(
        due = due,
        learned = remembered?.size ?: 0,
        exploreLabel = exploreLabel,
        onReview = onReview,
        onExplore = onExplore,
        hasRecommendedSession = hasRecommendedSession,
        recommendedSlot = recommendedSlot,
        practiceSlot = practiceSlot,
    )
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
    onStatistics: (LocalDate) -> Unit,
    localDue: Int? = null,
    exploreLabel: String = "Chủ đề",
    practiceSlot: (@Composable () -> Unit)? = null,
    recommendedSlot: (@Composable (hasDueReviews: Boolean, compactUnavailable: Boolean) -> Unit)? = null,
    hasRecommendedSession: Boolean = false,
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
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    Column(
        Modifier.fillMaxWidth().animateContentSize(if (reduceMotion) snap() else spring()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        when {
            dashboard != null -> {
                VocabularyGrowth(
                    dashboard.date,
                    dashboard.remembered,
                    history,
                    historyError,
                    onRetry = { historyRetry++ },
                    onStatistics = { onStatistics(dashboard.date) },
                )
                val effectiveDue = localDue ?: dashboard.due
                TodayPrioritizedActions(
                    due = effectiveDue,
                    learned = dashboard.remembered,
                    exploreLabel = exploreLabel,
                    onReview = onReview,
                    onExplore = onExplore,
                    hasRecommendedSession = hasRecommendedSession,
                    recommendedSlot = recommendedSlot,
                    practiceSlot = practiceSlot,
                )
            }
            error -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Chưa cập nhật tiến độ", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { retry++ }) { Text("Thử lại") }
                }
                if (localDue != null && localDue > 0) {
                    TodayPrioritizedActions(
                        due = localDue,
                        learned = 0,
                        exploreLabel = exploreLabel,
                        onReview = onReview,
                        onExplore = onExplore,
                        hasRecommendedSession = hasRecommendedSession,
                        recommendedSlot = recommendedSlot,
                        practiceSlot = practiceSlot,
                    )
                } else {
                    practiceSlot?.invoke()
                    recommendedSlot?.invoke(false, true)
                }
            }
            else -> {
                DashboardLoadingPlaceholder()
                practiceSlot?.invoke()
                recommendedSlot?.invoke(false, true)
            }
        }
    }
}

@Composable
private fun DashboardLoadingPlaceholder() {
    FallenCard(color = SurfaceLow) {
        Text("Đang tải tiến độ hôm nay...", color = Ink, style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier
                .fillMaxWidth(0.55f)
                .height(36.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().clip(CircleShape),
            color = Primary,
            trackColor = Rule,
        )
    }
}

@Composable
internal fun TodayPrioritizedActions(
    due: Int,
    learned: Int,
    exploreLabel: String,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    hasRecommendedSession: Boolean,
    recommendedSlot: (@Composable (hasDueReviews: Boolean, compactUnavailable: Boolean) -> Unit)?,
    practiceSlot: (@Composable () -> Unit)?,
) {
    val movableRec = remember(recommendedSlot) {
        recommendedSlot?.let { slot ->
            movableContentOf<Boolean, Boolean> { hasDue, compactUnavailable ->
                slot(hasDue, compactUnavailable)
            }
        }
    }
    when {
        due > 0 -> {
            ReviewAction(due, learned, onReview, onExplore, exploreLabel = exploreLabel)
            if (hasRecommendedSession) {
                movableRec?.invoke(true, true)
            }
            practiceSlot?.invoke()
            if (!hasRecommendedSession) {
                movableRec?.invoke(true, true)
            }
        }
        hasRecommendedSession -> {
            movableRec?.invoke(false, true)
            ReviewAction(due, learned, onReview, onExplore, compactWhenDone = true, exploreLabel = exploreLabel)
            practiceSlot?.invoke()
        }
        else -> {
            ReviewAction(due, learned, onReview, onExplore, exploreLabel = exploreLabel)
            practiceSlot?.invoke()
            movableRec?.invoke(false, true)
        }
    }
}

@Composable
private fun ReviewAction(
    due: Int,
    learned: Int,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    compactWhenDone: Boolean = false,
    exploreLabel: String = "Chủ đề",
) {
    val (statusLabel, statusTone) = when {
        due > 0 -> "Cần ôn tập" to StatusTone.WARNING
        learned == 0 -> "Khởi động" to StatusTone.INFO
        else -> "Hoàn thành" to StatusTone.SUCCESS
    }
    if (compactWhenDone && due == 0) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = White,
            border = BorderStroke(1.dp, Rule),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(label = statusLabel, tone = statusTone)
                        Text(
                            if (learned == 0) "Sẵn sàng bắt đầu" else "Hôm nay đã ôn xong",
                            color = Ink,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Text(
                        "Chọn thêm từ theo ${exploreLabel.lowercase()}",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Surface(
                    onClick = onExplore,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home_next_action"),
                    shape = MaterialTheme.shapes.medium,
                    color = SurfaceLow,
                    border = BorderStroke(1.dp, Rule),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(exploreLabel, color = Primary, style = MaterialTheme.typography.labelLarge)
                        FallenIcon(AppIcon.Next, Modifier.size(16.dp), tint = Primary)
                    }
                }
            }
        }
        return
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = White,
        border = BorderStroke(1.dp, Rule),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Bước tiếp theo", color = Muted, style = MaterialTheme.typography.labelMedium)
                StatusPill(label = statusLabel, tone = statusTone)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when {
                        due > 0 -> "$due từ đến lúc ôn"
                        learned == 0 -> "Bắt đầu học từ mới"
                        else -> "Hôm nay đã ôn xong"
                    },
                    color = Ink,
                    style = if (due > 0) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (due > 0) "Gặp lại những từ bạn đã học." else "Chọn một chủ đề để học thêm.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            ActionButton(
                label = if (due > 0) "Ôn $due từ" else "Học thêm từ",
                modifier = Modifier.testTag("home_next_action"),
                trailingIcon = AppIcon.Next,
                onClick = if (due > 0) onReview else onExplore,
            )
        }
    }
}

@Composable
internal fun PracticeCard(
    title: String,
    description: String,
    icon: AppIcon,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 132.dp),
        color = White,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, Rule),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(44.dp).background(Tint, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    FallenIcon(icon, Modifier.size(22.dp), tint = Primary)
                }
                FallenIcon(AppIcon.Next, Modifier.padding(top = 4.dp).size(18.dp), tint = Muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    description,
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun HomeShortcutCard(
    title: String,
    description: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = White,
        border = BorderStroke(1.dp, Rule),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(Tint, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, color = Ink, style = MaterialTheme.typography.titleSmall)
                    if (badge != null) {
                        StatusPill(label = badge, tone = StatusTone.INFO)
                    }
                }
                Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
        }
    }
}
