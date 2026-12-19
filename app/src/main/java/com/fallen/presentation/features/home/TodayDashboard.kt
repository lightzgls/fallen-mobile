package com.fallen.presentation.features.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.port.TodayRepository
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

@Composable
internal fun TodayDashboard(
    store: TodayRepository,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    onStatistics: (LocalDate) -> Unit,
    localDue: Int? = null,
    exploreLabel: String = "Chủ đề",
    practiceSlot: (@Composable () -> Unit)? = null,
    recommendedSlot: (@Composable (hasDueReviews: Boolean, compactUnavailable: Boolean) -> Unit)? = null,
    hasRecommendedSession: Boolean = false,
) {
    var data by remember(store) { mutableStateOf(store.latest) }
    var error by remember(store) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, retry, localDue) {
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
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    Column(
        Modifier.fillMaxWidth().animateContentSize(if (reduceMotion) snap() else spring()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            dashboard != null -> {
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
                VocabularyGrowth(
                    today = dashboard.date,
                    total = dashboard.remembered,
                    history = dashboard.history,
                    failed = error,
                    onRetry = { retry++ },
                    onStatistics = { onStatistics(dashboard.date) },
                )
            }
            error -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.chua_the_cap_nhat_tien_do), Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.thu_lai)) }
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
                practiceSlot?.invoke()
                recommendedSlot?.invoke(false, true)
            }
        }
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
                Text(
                    if (learned == 0) "Học từ đầu tiên" else "Hôm nay đã ôn xong",
                    modifier = Modifier.weight(1f),
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                )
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
        color = Tint,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (due > 0) {
                    Text(
                        due.toString(),
                        color = Primary,
                        style = MaterialTheme.typography.displayMedium,
                    )
                }
                Text(
                    when {
                        due > 0 -> "từ đến hạn ôn"
                        learned == 0 -> "Học từ đầu tiên"
                        else -> "Hôm nay đã ôn xong"
                    },
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                ReviewCards()
            }
            ActionButton(
                label = if (due > 0) "Bắt đầu ôn" else "Chọn chủ đề",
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
                Text(title, color = Ink, style = MaterialTheme.typography.titleSmall)
                Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
        }
    }
}
