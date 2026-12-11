package com.fallen.presentation.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.data.local.InterestDraftStore
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.LearningTopicsRepository
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.Asset
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.OnPrimary
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.White

@Composable
internal fun InterestSelectionFlow(
    owner: String,
    store: InterestDraftStore,
    speech: SpeechPlayer,
    profileStore: LearnerProfileStore,
    placementRepository: PlacementRepository,
    editingExisting: Boolean = false,
    topicsRepository: LearningTopicsRepository? = null,
    onFinished: () -> Unit,
) {
    val controller = remember(owner, store, editingExisting, topicsRepository) {
        InterestSelectionController(owner, store, editingExisting, loadingTopics = topicsRepository != null)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()
    var topicsRetryNonce by remember(owner, topicsRepository) { mutableIntStateOf(0) }

    LaunchedEffect(controller, topicsRepository, topicsRetryNonce) {
        if (topicsRepository != null) {
            controller.loadTopicsAsync(topicsRepository)
        }
    }

    when (uiState.step) {
        OnboardingStep.INTERESTS -> {
            BackHandler(enabled = editingExisting) {
                onFinished()
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Paper)
                    .safeDrawingPadding(),
            ) {
                InterestSelectionScreen(
                    uiState = uiState,
                    onToggleTopic = controller::toggleTopic,
                    onSkip = {
                        controller.skip()
                        onFinished()
                    },
                    onPrimaryAction = {
                        if (uiState.editingExisting) {
                            controller.complete()
                            onFinished()
                        } else {
                            controller.proceedToLevel()
                        }
                    },
                    onRetryTopics = if (topicsRepository != null) {
                        { topicsRetryNonce++ }
                    } else {
                        null
                    },
                    onBack = if (uiState.editingExisting) onFinished else null,
                )
            }
        }
        OnboardingStep.LEVEL_HANDOFF -> LevelPlacementFlow(
            owner = owner,
            selectedTopicIds = uiState.topics.map(InterestTopic::id).filter { it in uiState.selectedTopicIds },
            selectedTopicLabels = uiState.selectedLabels(),
            speech = speech,
            profileStore = profileStore,
            placementRepository = placementRepository,
            standalone = false,
            onBack = controller::backFromLevel,
            onFinished = {
                controller.complete()
                onFinished()
            },
        )
    }
}

@Composable
private fun ColumnScope.InterestSelectionScreen(
    uiState: InterestUiState,
    onToggleTopic: (String) -> Unit,
    onSkip: () -> Unit,
    onPrimaryAction: () -> Unit,
    onRetryTopics: (() -> Unit)?,
    onBack: (() -> Unit)?,
) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    Header(
        title = if (uiState.editingExisting) "Sở thích học tập" else "Chọn sở thích",
        back = onBack,
        trailing = {
            if (!uiState.editingExisting) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_skip"),
                ) {
                    Text("Bỏ qua", color = Primary)
                }
            }
        },
        subtitle = if (uiState.editingExisting) "Cá nhân hóa lộ trình" else "Bước 1/2 · Cá nhân hóa",
        compact = true,
    )
    if (!uiState.editingExisting) {
        LinearProgressIndicator(
            progress = { 0.5f },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
            color = Primary,
            trackColor = Rule,
        )
    }

    val assets = LocalContext.current.assets
    val topicCovers = remember(assets) { assets.list("figma").orEmpty().toSet() }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
    ) {
        item(key = "header_controls", span = StaggeredGridItemSpan.FullLine) {
            Column(
                modifier = Modifier.animateContentSize(if (reduceMotion) snap() else spring()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Bạn muốn học tiếng Anh theo chủ đề nào?",
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Chọn các chủ đề bạn quan tâm để cá nhân hóa buổi học.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (uiState.loadingTopics) {
                    Text(
                        text = "Đang tải danh sách chủ đề",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .testTag("topics_loading"),
                        color = Primary,
                        trackColor = Rule,
                    )
                }
                uiState.topicsError?.let { errorMessage ->
                    StatusBanner(
                        message = errorMessage,
                        modifier = Modifier.testTag("topics_load_error"),
                        tone = StatusTone.WARNING,
                        title = "Chưa tải được chủ đề",
                        actionLabel = if (onRetryTopics != null) "Thử lại" else null,
                        onAction = onRetryTopics,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        if (!uiState.loadingTopics && uiState.topics.isEmpty() && uiState.topicsError == null) {
            item(key = "topics_empty", span = StaggeredGridItemSpan.FullLine) {
                EmptyState(
                    title = "Chưa có chủ đề học tập",
                    subtitle = "Bạn có thể bỏ qua bước này.",
                    icon = AppIcon.Decks,
                    actionLabel = if (onRetryTopics != null) "Thử lại" else null,
                    onAction = onRetryTopics,
                )
            }
        } else if (!uiState.loadingTopics) {
            itemsIndexed(uiState.topics, key = { _, topic -> topic.id }) { index, topic ->
                InterestTopicCard(
                    topic = topic,
                    coverAsset = topic.coverAsset ?: "topic-${topic.id}.jpg".takeIf(topicCovers::contains),
                    paletteIndex = index,
                    selected = topic.id in uiState.selectedTopicIds,
                    onToggle = { onToggleTopic(topic.id) },
                )
            }
        }
    }

    HorizontalDivider(color = Rule)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .animateContentSize(if (reduceMotion) snap() else spring())
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val summary = if (uiState.selectedCount > 0) {
            "Đã chọn ${uiState.selectedCount} chủ đề"
        } else {
            "Chọn ít nhất 1 chủ đề hoặc bỏ qua"
        }
        if (!uiState.loadingTopics && uiState.topics.isNotEmpty()) {
            Text(
                text = summary,
                color = if (uiState.selectedCount > 0) Primary else Muted,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        ActionButton(
            label = if (uiState.editingExisting) "Lưu sở thích" else "Tiếp tục chọn trình độ",
            modifier = Modifier.testTag(if (uiState.editingExisting) "onboarding_save" else "onboarding_continue"),
            enabled = uiState.canContinue,
            onClick = onPrimaryAction,
        )
    }
}

@Composable
private fun InterestTopicCard(
    topic: InterestTopic,
    coverAsset: String?,
    paletteIndex: Int,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val hasPhoto = !coverAsset.isNullOrBlank()
    val prefs = LocalStudyPreferences.current
    val reduceMotion = prefs.reduceMotion
    val haptics = LocalHapticFeedback.current
    val tonalGradient = when (paletteIndex % 3) {
        0 -> listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHigh)
        1 -> listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.surfaceContainer)
        else -> listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.surfaceContainerLow)
    }
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.5.dp else 1.dp,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "topic_border_width",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Primary else Rule,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "topic_border_color",
    )
    val badgeBg by animateColorAsState(
        targetValue = when {
            selected -> Primary
            hasPhoto -> Color.Black.copy(alpha = 0.45f)
            else -> White.copy(alpha = 0.90f)
        },
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "topic_badge_bg",
    )
    val badgeBorder by animateColorAsState(
        targetValue = if (selected) Primary else if (hasPhoto) Color.White.copy(alpha = 0.85f) else Rule,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "topic_badge_border",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = topic.cardHeightDp.dp)
            .clip(shape)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = shape,
            )
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = {
                    if (prefs.haptics) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onToggle()
                },
            )
            .testTag("topic_card_${topic.id}"),
    ) {
        if (hasPhoto) {
            Asset(
                filename = coverAsset,
                modifier = Modifier.matchParentSize(),
                description = topic.titleVi,
                scale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.12f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(tonalGradient)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = topic.cardHeightDp.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                if (!hasPhoto) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(White.copy(alpha = 0.90f))
                            .border(1.dp, Rule, MaterialTheme.shapes.small),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = topic.titleEn.take(2).uppercase(),
                            color = Primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Spacer(Modifier.size(1.dp))
                }

                // Top-right selection badge
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(width = 1.5.dp, color = badgeBorder, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selected,
                        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(150)) + scaleIn(
                            initialScale = 0.75f,
                            animationSpec = tween(150),
                        ),
                        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)),
                    ) {
                        FallenIcon(icon = AppIcon.Check, modifier = Modifier.size(16.dp), tint = OnPrimary)
                    }
                }
            }

            // Bottom bilingual labels
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = topic.titleVi,
                    color = if (hasPhoto) Color.White else Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(topic.titleEn, topic.subtitle).filter(String::isNotBlank).joinToString(" · "),
                    color = if (hasPhoto) Color.White.copy(alpha = 0.88f) else Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
