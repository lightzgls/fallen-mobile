package com.fallen.presentation.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.InterestTopic
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.Asset
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.OnPrimary
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.White

@Composable
internal fun InterestSelectionFlow(
    owner: String,
    store: InterestDraftStore,
    editingExisting: Boolean = false,
    onFinished: () -> Unit,
) {
    val controller = remember(owner, store, editingExisting) {
        InterestSelectionController(owner, store, editingExisting)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()

    BackHandler(enabled = uiState.step == OnboardingStep.LEVEL_HANDOFF || editingExisting) {
        when (uiState.step) {
            OnboardingStep.LEVEL_HANDOFF -> controller.backFromLevel()
            OnboardingStep.INTERESTS -> if (editingExisting) onFinished()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper)
            .safeDrawingPadding(),
    ) {
        when (uiState.step) {
            OnboardingStep.INTERESTS -> InterestSelectionScreen(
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
                onBack = if (uiState.editingExisting) onFinished else null,
            )
            OnboardingStep.LEVEL_HANDOFF -> LevelStepPlaceholder(
                selectedLabels = uiState.selectedLabels(),
                onBack = controller::backFromLevel,
                onContinue = {
                    controller.complete()
                    onFinished()
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.InterestSelectionScreen(
    uiState: InterestUiState,
    onToggleTopic: (String) -> Unit,
    onSkip: () -> Unit,
    onPrimaryAction: () -> Unit,
    onBack: (() -> Unit)?,
) {
    Header(
        title = if (uiState.editingExisting) "Sở thích học tập" else "Bước 1/2 · Sở thích",
        back = onBack,
        trailing = {
            if (!uiState.editingExisting) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("onboarding_skip"),
                ) {
                    Text("Bỏ qua", color = Primary)
                }
            }
        },
    )

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
    ) {
        item(key = "header_controls", span = StaggeredGridItemSpan.FullLine) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Spacer(Modifier.height(4.dp))
            }
        }

        itemsIndexed(uiState.topics, key = { _, topic -> topic.id }) { index, topic ->
            InterestTopicCard(
                topic = topic,
                paletteIndex = index,
                selected = topic.id in uiState.selectedTopicIds,
                onToggle = { onToggleTopic(topic.id) },
            )
        }
    }

    HorizontalDivider(color = Rule)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val summary = if (uiState.selectedCount > 0) {
            "Đã chọn ${uiState.selectedCount} chủ đề"
        } else {
            "Chọn ít nhất 1 chủ đề hoặc bỏ qua"
        }
        Text(
            text = summary,
            color = if (uiState.selectedCount > 0) Primary else Muted,
            style = MaterialTheme.typography.labelLarge,
        )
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
    paletteIndex: Int,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val hasPhoto = !topic.coverAsset.isNullOrBlank()
    val tonalGradient = when (paletteIndex % 3) {
        0 -> listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHigh)
        1 -> listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.surfaceContainer)
        else -> listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.surfaceContainerLow)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(topic.cardHeightDp.dp)
            .clip(shape)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) Primary else Rule,
                shape = shape,
            )
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .testTag("topic_card_${topic.id}"),
    ) {
        if (hasPhoto) {
            Asset(
                filename = topic.coverAsset,
                modifier = Modifier.fillMaxSize(),
                description = topic.titleVi,
                scale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(tonalGradient)),
            )
            Box(
                Modifier
                    .padding(14.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(White.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = topic.titleEn.take(2).uppercase(),
                    color = Primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        // Top-right selection badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    when {
                        selected -> Primary
                        hasPhoto -> Color.Black.copy(alpha = 0.35f)
                        else -> White.copy(alpha = 0.75f)
                    },
                )
                .border(
                    width = 1.5.dp,
                    color = if (selected) Primary else if (hasPhoto) Color.White.copy(alpha = 0.85f) else Rule,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                FallenIcon(icon = AppIcon.Check, modifier = Modifier.size(16.dp), tint = OnPrimary)
            }
        }

        // Bottom bilingual labels
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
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
                text = "${topic.titleEn} · ${topic.subtitle}",
                color = if (hasPhoto) Color.White.copy(alpha = 0.86f) else Muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelStepPlaceholder(
    selectedLabels: List<String>,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(Modifier.fillMaxSize().testTag("onboarding_level_step")) {
        Header("Bước 2/2 · Trình độ", back = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FallenCard(color = Tint) {
                Text(
                    text = "Sở thích đã lưu (${selectedLabels.size})",
                    color = Primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Bạn có thể quay lại chỉnh sửa bất cứ lúc nào mà không mất các lựa chọn này.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    selectedLabels.forEach { label ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = White,
                            border = BorderStroke(1.dp, Rule),
                        ) {
                            Text(
                                text = label,
                                color = Ink,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            FallenCard {
                Text(
                    text = "Chọn trình độ & bài xếp lớp",
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Bước chọn trình độ A1–B1 hoặc làm bài kiểm tra xếp lớp (LVL-02) sẽ nối tiếp tại đây.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlineButton(
                label = "Chỉnh lại sở thích",
                modifier = Modifier.testTag("onboarding_back_to_interests"),
                onClick = onBack,
            )
            ActionButton(
                label = "Vào học ngay",
                modifier = Modifier.testTag("onboarding_finish_temp"),
                onClick = onContinue,
            )
        }
    }
}
