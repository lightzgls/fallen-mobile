package com.fallen.presentation.features.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedSessionSource
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.RecommendedSessionCache
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.SurfaceLow
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.Warning
import com.fallen.presentation.components.WarningSurface
import com.fallen.presentation.components.White
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class RecommendedSessionUiState(
    val session: RecommendedSession? = null,
    val source: RecommendedSessionSource? = null,
    val loading: Boolean = false,
    val offlineFallback: Boolean = false,
    val error: String? = null,
)

internal class RecommendedSessionController(
    private val owner: String,
    private val profileStore: LearnerProfileStore,
    private val repository: RecommendationRepository,
    private val cache: RecommendedSessionCache,
    private val feedbackStore: AdaptiveFeedbackStore? = null,
) {
    private val mutable: MutableStateFlow<RecommendedSessionUiState>

    init {
        val cached = available(cache.read(owner))
        mutable = MutableStateFlow(
            RecommendedSessionUiState(
                session = cached,
                source = cached?.let { RecommendedSessionSource.CACHED },
            ),
        )
    }

    val state: StateFlow<RecommendedSessionUiState> = mutable.asStateFlow()

    private fun available(session: RecommendedSession?): RecommendedSession? {
        if (session == null || !session.releaseId.startsWith("kala-local-")) return session
        val seen = feedbackStore?.encountered(owner).orEmpty()
        val remaining = session.items.filterNot { it.meaningId in seen }
        return session.copy(items = remaining).takeIf { remaining.isNotEmpty() }
    }

    suspend fun refresh() {
        mutable.update { it.copy(session = available(it.session), loading = true, error = null) }
        try {
            val profile = profileStore.read(owner)
            val feedback = feedbackStore?.snapshot(owner) ?: AdaptiveFeedbackSnapshot()
            val fresh = repository.fetchSession(owner, profile, feedback)
            cache.save(owner, fresh)
            val ready = available(fresh)
            mutable.update {
                it.copy(
                    session = ready,
                    source = ready?.let { RecommendedSessionSource.LIVE },
                    loading = false,
                    offlineFallback = false,
                    error = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.update { current ->
                val cached = available(current.session)
                if (cached != null) {
                    current.copy(
                        session = cached,
                        source = RecommendedSessionSource.CACHED,
                        loading = false,
                        offlineFallback = true,
                        error = null,
                    )
                } else {
                    current.copy(
                        session = null,
                        source = null,
                        loading = false,
                        offlineFallback = false,
                        error = "Chưa tải được buổi học gợi ý. Bạn vẫn có thể học các phần khác.",
                    )
                }
            }
        }
    }
}

@Composable
internal fun RecommendedSessionSection(
    owner: String,
    profileStore: LearnerProfileStore,
    repository: RecommendationRepository,
    cache: RecommendedSessionCache,
    feedbackStore: AdaptiveFeedbackStore? = null,
    refreshKey: Int = 0,
    onStartNow: (RecommendedSession) -> Unit,
    hasDueReviews: Boolean = false,
    compactUnavailable: Boolean = false,
    onSessionAvailabilityChanged: ((Boolean) -> Unit)? = null,
) {
    val controller = remember(owner, profileStore, repository, cache, feedbackStore) {
        RecommendedSessionController(owner, profileStore, repository, cache, feedbackStore)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(controller, refreshKey) {
        controller.refresh()
    }
    val hasSession = uiState.session != null
    LaunchedEffect(hasSession, onSessionAvailabilityChanged) {
        onSessionAvailabilityChanged?.invoke(hasSession)
    }

    RecommendedSessionCard(
        uiState = uiState,
        onStartNow = onStartNow,
        onRefresh = { scope.launch { controller.refresh() } },
        hasDueReviews = hasDueReviews,
        compactUnavailable = compactUnavailable,
    )
}

internal fun estimatedRecommendedMinutes(wordCount: Int): Int =
    ((wordCount * 35 + 59) / 60).coerceAtLeast(1)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendedSessionCard(
    uiState: RecommendedSessionUiState,
    onStartNow: (RecommendedSession) -> Unit,
    onRefresh: () -> Unit,
    hasDueReviews: Boolean = false,
    compactUnavailable: Boolean = false,
) {
    val session = uiState.session
    if (session != null && hasDueReviews) {
        RecommendedSessionCompactCard(
            session = session,
            loading = uiState.loading,
            onStartNow = { onStartNow(session) },
            onRefresh = onRefresh,
        )
        return
    }
    if (session == null && compactUnavailable) {
        RecommendedSessionCompactStatus(uiState = uiState, onRefresh = onRefresh)
        return
    }
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    FallenCard(
        modifier = Modifier
            .testTag("recommended_session_card")
            .animateContentSize(animationSpec = if (reduceMotion) snap() else spring()),
        color = Tint,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GỢI Ý HÔM NAY",
                    color = Primary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                uiState.session?.let { session ->
                    StatusPill(
                        label = session.effectiveLevel.code,
                        tone = StatusTone.INFO,
                    )
                }
            }
            TextButton(
                onClick = onRefresh,
                enabled = !uiState.loading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("recommended_refresh"),
            ) {
                FallenIcon(
                    AppIcon.Refresh,
                    Modifier.size(16.dp),
                    tint = if (uiState.loading) Muted else Primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (uiState.loading && uiState.session != null) "Đang tải..." else "Làm mới",
                    color = if (uiState.loading) Muted else Primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        when {
            session != null -> {
                val minutes = estimatedRecommendedMinutes(session.wordCount)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = session.title,
                        color = Ink,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "${session.topicLabel} · ${session.wordCount} từ · ~$minutes phút",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                val showOfflineBadge = uiState.offlineFallback || uiState.source == RecommendedSessionSource.CACHED
                if (session.adaptationSummary != null || showOfflineBadge) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        session.adaptationSummary?.let { adaptation ->
                            StatusPill(
                                label = adaptation.reasonLabel,
                                modifier = Modifier.testTag("recommended_adaptation_badge"),
                                tone = StatusTone.INFO,
                                icon = AppIcon.Info,
                            )
                        }
                        if (showOfflineBadge) {
                            StatusPill(
                                label = "Đã lưu trên thiết bị · Mở được khi mất mạng",
                                modifier = Modifier.testTag("recommended_offline_badge"),
                                tone = if (uiState.offlineFallback) StatusTone.WARNING else StatusTone.NEUTRAL,
                                icon = AppIcon.History,
                            )
                        }
                    }
                }

                if (session.items.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        session.items.take(3).forEach { item ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (item.isChallenge) WarningSurface else White.copy(alpha = 0.72f),
                            ) {
                                Text(
                                    text = if (item.isChallenge) "${item.spelling} · thử thách" else item.spelling,
                                    color = if (item.isChallenge) Warning else Ink,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                if (uiState.loading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = Primary,
                        trackColor = Rule,
                    )
                }

                ActionButton(
                    label = "Học ngay",
                    modifier = Modifier.testTag("recommended_study_now"),
                    trailingIcon = AppIcon.Next,
                    onClick = { onStartNow(session) },
                )
            }
            uiState.loading -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Đang chuẩn bị buổi học gợi ý...",
                        color = Ink,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.7f)
                            .height(14.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(SurfaceLow),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.5f)
                            .height(14.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(SurfaceLow),
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = Primary,
                        trackColor = Rule,
                    )
                }
            }
            uiState.error != null -> {
                ErrorText(uiState.error, retry = onRefresh)
            }
            else -> {
                EmptyState(
                    title = "Chưa có buổi học gợi ý",
                    subtitle = "Hãy làm mới hoặc chọn một chủ đề bên dưới để bắt đầu học.",
                    icon = AppIcon.Decks,
                    actionLabel = "Làm mới gợi ý",
                    onAction = onRefresh,
                )
            }
        }
    }
}

@Composable
private fun RecommendedSessionCompactCard(
    session: RecommendedSession,
    loading: Boolean,
    onStartNow: () -> Unit,
    onRefresh: () -> Unit,
) {
    val minutes = estimatedRecommendedMinutes(session.wordCount)
    FallenCard(
        modifier = Modifier.testTag("recommended_session_card"),
        color = Tint,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GỢI Ý THÊM",
                    color = Primary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusPill(label = session.effectiveLevel.code, tone = StatusTone.INFO)
            }
            TextButton(
                onClick = onRefresh,
                enabled = !loading,
                modifier = Modifier.heightIn(min = 48.dp).testTag("recommended_refresh"),
            ) {
                Text(
                    text = if (loading) "Đang tải..." else "Làm mới",
                    color = if (loading) Muted else Primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = session.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${session.topicLabel} · ${session.wordCount} từ · ~$minutes phút",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = onStartNow,
                modifier = Modifier.heightIn(min = 48.dp).testTag("recommended_study_now"),
                shape = MaterialTheme.shapes.medium,
                color = White,
                border = BorderStroke(1.dp, Rule),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Học", color = Primary, style = MaterialTheme.typography.labelLarge)
                    FallenIcon(AppIcon.Next, Modifier.size(16.dp), tint = Primary)
                }
            }
        }
    }
}

@Composable
private fun RecommendedSessionCompactStatus(
    uiState: RecommendedSessionUiState,
    onRefresh: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("recommended_session_card"),
        shape = MaterialTheme.shapes.large,
        color = SurfaceLow,
        border = BorderStroke(1.dp, Rule),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = when {
                    uiState.loading -> "Đang chuẩn bị buổi học gợi ý..."
                    uiState.error != null -> "Chưa tải được buổi học gợi ý"
                    else -> "Chưa có buổi học gợi ý"
                },
                modifier = Modifier.weight(1f),
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (uiState.loading) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Primary, strokeWidth = 2.dp)
            } else {
                TextButton(
                    onClick = onRefresh,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("recommended_refresh"),
                ) {
                    Text(
                        text = if (uiState.error != null) "Thử lại" else "Làm mới",
                        color = Primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
