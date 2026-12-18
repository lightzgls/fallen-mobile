package com.fallen.presentation.features.home

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.material3.IconButton
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.core.errors.LearningException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import com.fallen.presentation.components.Asset
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedSessionSource
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.RecommendedSessionCache
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.White
import kotlinx.coroutines.launch

internal data class RecommendedSessionUiState(
    val session: RecommendedSession? = null,
    val source: RecommendedSessionSource? = null,
    val loading: Boolean = false,
    val offlineFallback: Boolean = false,
    val unchanged: Boolean = false,
    val preview: Boolean = false,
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

    private companion object {
        const val REFRESH_TIMEOUT_MILLIS = 15_000L
    }

    private fun available(session: RecommendedSession?): RecommendedSession? {
        if (session == null || !session.releaseId.startsWith("kala-local-")) return session
        val seen = feedbackStore?.encountered(owner).orEmpty()
        val remaining = session.items.filterNot { it.meaningId in seen }
        return session.copy(items = remaining).takeIf { remaining.isNotEmpty() }
    }

    suspend fun refresh(manual: Boolean = false) {
        val current = mutable.value.session
        val excluded = if (manual) current?.items.orEmpty().map { it.meaningId }.toSet() else emptySet()
        mutable.update { it.copy(session = available(it.session), loading = true, error = null, unchanged = false) }
        try {
            val profile = profileStore.read(owner)
            val feedback = feedbackStore?.snapshot(owner) ?: AdaptiveFeedbackSnapshot()
            // A recommendation takes several backend calls; past this, show the cached session or a retry.
            val fresh = withTimeoutOrNull(REFRESH_TIMEOUT_MILLIS) {
                if (excluded.isEmpty()) {
                    repository.fetchSession(owner, profile, feedback)
                } else {
                    repository.fetchAlternative(owner, profile, feedback, excluded)
                }
            } ?: throw LearningException("DEADLINE_EXCEEDED")
            val ready = available(fresh)?.takeIf { it.items.isNotEmpty() }
            if (manual && current != null && ready?.items.orEmpty().none { it.meaningId !in excluded }) {
                mutable.update { it.copy(loading = false, offlineFallback = false, unchanged = true) }
                return
            }
            if (ready != null) cache.save(owner, fresh)
            mutable.update {
                it.copy(
                    session = ready,
                    preview = manual,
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
        onRefresh = { scope.launch { controller.refresh(manual = true) } },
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
    if (session == null && compactUnavailable) {
        RecommendedSessionCompactStatus(uiState = uiState, onRefresh = onRefresh)
        return
    }
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    var showReason by remember(session?.id) { mutableStateOf(false) }
    FallenCard(
        modifier = Modifier
            .testTag("recommended_session_card")
            .animateContentSize(animationSpec = if (reduceMotion) snap() else tween(180)),
        color = White,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.goi_y_hom_nay),
                modifier = Modifier.weight(1f),
                color = Ink,
                style = MaterialTheme.typography.titleLarge,
            )
            session?.adaptationSummary?.let {
                IconButton(
                    onClick = { showReason = !showReason },
                    modifier = Modifier.testTag("recommended_adaptation_badge"),
                ) {
                    FallenIcon(AppIcon.Info, Modifier.size(20.dp), if (showReason) "Ẩn lý do gợi ý" else "Vì sao gợi ý buổi học này?", tint = Primary)
                }
            }
            IconButton(
                onClick = onRefresh,
                enabled = !uiState.loading,
                modifier = Modifier.size(48.dp).testTag("recommended_refresh"),
            ) {
                if (uiState.loading) {
                    val refreshing = stringResource(R.string.dang_lam_moi)
                    CircularProgressIndicator(
                        Modifier.size(20.dp).semantics { contentDescription = refreshing },
                        color = Primary, strokeWidth = 2.dp,
                    )
                } else {
                    FallenIcon(AppIcon.Refresh, Modifier.size(22.dp), "Làm mới", tint = Primary)
                }
            }
        }

        when {
            session != null -> {
                val minutes = estimatedRecommendedMinutes(session.wordCount)
                if (session.topicId in setOf("food", "daily", "travel", "camping", "work")) {
                    Asset(
                        filename = "topic-${session.topicId}.jpg",
                        modifier = Modifier.fillMaxWidth().height(if (hasDueReviews) 96.dp else 128.dp).clip(MaterialTheme.shapes.medium),
                        scale = ContentScale.Crop,
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(session.title.removePrefix("Buổi học · "), color = Ink, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${session.effectiveLevel.code} · ${session.wordCount} từ · $minutes phút",
                            color = Muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (uiState.unchanged) {
                            Text(stringResource(R.string.chua_co_goi_y_khac), color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else if (uiState.offlineFallback || uiState.source == RecommendedSessionSource.CACHED) {
                            Text(
                                if (uiState.offlineFallback) "Không thể làm mới. Đang dùng bản đã lưu." else "Có thể học ngoại tuyến",
                                Modifier.testTag("recommended_offline_badge"),
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else if (uiState.preview) {
                            Text(
                                session.items.take(3).joinToString(" · ") { it.spelling },
                                color = Primary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onStartNow(session) },
                        modifier = Modifier.size(48.dp).testTag("recommended_study_now"),
                        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(),
                    ) {
                        FallenIcon(AppIcon.Play, Modifier.size(26.dp), "Học ngay")
                    }
                }
                if (showReason) {
                    session.adaptationSummary?.let {
                        Text(it.reasonLabel, color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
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
