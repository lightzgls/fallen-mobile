package com.fallen.presentation.features.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedSessionSource
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.RecommendedSessionCache
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.Tint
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
        val cached = cache.read(owner)
        mutable = MutableStateFlow(
            RecommendedSessionUiState(
                session = cached,
                source = cached?.let { RecommendedSessionSource.CACHED },
            ),
        )
    }

    val state: StateFlow<RecommendedSessionUiState> = mutable.asStateFlow()

    suspend fun refresh() {
        mutable.update { it.copy(loading = true, error = null) }
        try {
            val profile = profileStore.read(owner)
            val feedback = feedbackStore?.snapshot(owner) ?: AdaptiveFeedbackSnapshot()
            val fresh = repository.fetchSession(owner, profile, feedback)
            cache.save(owner, fresh)
            mutable.update {
                it.copy(
                    session = fresh,
                    source = RecommendedSessionSource.LIVE,
                    loading = false,
                    offlineFallback = false,
                    error = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.update { current ->
                if (current.session != null) {
                    current.copy(
                        source = RecommendedSessionSource.CACHED,
                        loading = false,
                        offlineFallback = true,
                        error = null,
                    )
                } else {
                    current.copy(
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
) {
    val controller = remember(owner, profileStore, repository, cache, feedbackStore) {
        RecommendedSessionController(owner, profileStore, repository, cache, feedbackStore)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(controller, refreshKey) {
        controller.refresh()
    }

    RecommendedSessionCard(
        uiState = uiState,
        onStartNow = onStartNow,
        onRefresh = { scope.launch { controller.refresh() } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendedSessionCard(
    uiState: RecommendedSessionUiState,
    onStartNow: (RecommendedSession) -> Unit,
    onRefresh: () -> Unit,
) {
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GỢI Ý HÔM NAY",
                    color = Primary,
                    style = MaterialTheme.typography.labelMedium,
                )
                uiState.session?.let { session ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = White,
                        border = BorderStroke(1.dp, Rule),
                    ) {
                        Text(
                            text = session.effectiveLevel.code,
                            color = Primary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            TextButton(
                onClick = onRefresh,
                enabled = !uiState.loading,
                modifier = Modifier.testTag("recommended_refresh"),
            ) {
                Text("Làm mới", color = if (uiState.loading) Muted else Primary)
            }
        }

        val session = uiState.session
        when {
            session != null -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = session.title,
                        color = Ink,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "${session.topicLabel} · ${session.wordCount} từ · ~5 phút",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    session.adaptationSummary?.let { adaptation ->
                        Text(
                            text = adaptation.reasonLabel,
                            color = Primary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.testTag("recommended_adaptation_badge"),
                        )
                    }
                }

                if (uiState.offlineFallback || uiState.source == RecommendedSessionSource.CACHED) {
                    Text(
                        text = "Đã lưu trên thiết bị · Mở được khi mất mạng",
                        color = Primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("recommended_offline_badge"),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    session.items.take(3).forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = White,
                            border = BorderStroke(1.dp, if (item.isChallenge) Primary else Rule),
                        ) {
                            Text(
                                text = if (item.isChallenge) "${item.spelling} · thử thách" else item.spelling,
                                color = if (item.isChallenge) Primary else Ink,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (uiState.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }

                ActionButton(
                    label = "Học ngay",
                    modifier = Modifier.testTag("recommended_study_now"),
                    onClick = { onStartNow(session) },
                )
            }
            uiState.loading -> {
                Text(
                    text = "Đang chuẩn bị buổi học gợi ý...",
                    color = Ink,
                    style = MaterialTheme.typography.bodyMedium,
                )
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            uiState.error != null -> {
                ErrorText(uiState.error, retry = onRefresh)
            }
        }
    }
}
