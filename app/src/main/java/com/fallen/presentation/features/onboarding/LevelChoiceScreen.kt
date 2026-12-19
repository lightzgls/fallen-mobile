package com.fallen.presentation.features.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.CefrLevel
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Header
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.OnPrimary
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LevelChoiceScreen(
    uiState: LevelPlacementUiState,
    selectedTopicLabels: List<String>,
    standalone: Boolean,
    onBack: () -> Unit,
    onSelectLevel: (CefrLevel) -> Unit,
    onStartPlacement: () -> Unit,
    onConfirmManual: () -> Unit,
) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    Column(Modifier.fillMaxSize().testTag("onboarding_level_step")) {
        Header(
            title = if (standalone) "Trình độ và xếp lớp" else "Chọn trình độ",
            back = onBack,
            subtitle = if (standalone) "Cập nhật mức học hiện tại" else "Bước 2/2 · Cá nhân hóa",
            compact = true,
        )
        if (!standalone) {
            LinearProgressIndicator(
                progress = { 1f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = Primary,
                trackColor = Rule,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .animateContentSize(if (reduceMotion) snap() else spring())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!standalone || selectedTopicLabels.isNotEmpty()) {
                FallenCard(color = SurfaceLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (selectedTopicLabels.isNotEmpty()) {
                                "Sở thích đã chọn (${selectedTopicLabels.size})"
                            } else {
                                "Sở thích học tập"
                            },
                            color = Ink,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        if (!standalone) {
                            TextButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_back_to_interests"),
                            ) {
                                Text(
                                    text = if (selectedTopicLabels.isNotEmpty()) "Chỉnh lại" else "Chọn ngay",
                                    color = Primary,
                                )
                            }
                        }
                    }
                    if (selectedTopicLabels.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            selectedTopicLabels.forEach { label ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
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
                    } else {
                        Text(
                            text = "Chưa chọn chủ đề nào — bạn có thể thêm để cá nhân hóa buổi học.",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            FallenCard(color = Tint) {
                Text(
                    text = "Chưa chắc trình độ?",
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Làm 12 câu từ vựng ngắn để tìm mức phù hợp từ A1 đến B1.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlineButton(
                    label = "Làm bài xếp lớp",
                    modifier = Modifier.testTag("level_start_placement"),
                    onClick = onStartPlacement,
                )
            }

            SectionHeading("Tự chọn trình độ")

            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CefrLevel.entries.forEach { level ->
                    val selected = uiState.selectedLevel == level
                    SelectableOptionCard(
                        selected = selected,
                        onClick = { onSelectLevel(level) },
                        modifier = Modifier.testTag("level_option_${level.code}"),
                    ) {
                        SelectionIndicator(selected = selected)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(level.titleVi, color = Ink, style = MaterialTheme.typography.titleMedium)
                            Text(level.descriptionVi, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        HorizontalDivider(color = Rule)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Paper)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Lưu trình độ",
                modifier = Modifier.testTag("level_confirm_manual"),
                enabled = uiState.selectedLevel != null,
                onClick = onConfirmManual,
            )
        }
    }
}

@Composable
internal fun SelectableOptionCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val prefs = LocalStudyPreferences.current
    val haptics = LocalHapticFeedback.current
    val colorSpec = if (prefs.reduceMotion) snap<Color>() else tween<Color>(160)
    val containerColor by animateColorAsState(
        targetValue = if (selected) Tint else White,
        animationSpec = colorSpec,
        label = "option_container_color",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Primary else Rule,
        animationSpec = colorSpec,
        label = "option_border_color",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.dp else 1.dp,
        animationSpec = if (prefs.reduceMotion) snap() else tween(160),
        label = "option_border_width",
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    if (prefs.haptics) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun SelectionIndicator(selected: Boolean) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val spec = if (reduceMotion) snap<Color>() else tween<Color>(150)
    val fill by animateColorAsState(
        targetValue = if (selected) Primary else White,
        animationSpec = spec,
        label = "selection_indicator_fill",
    )
    val border by animateColorAsState(
        targetValue = if (selected) Primary else Rule,
        animationSpec = spec,
        label = "selection_indicator_border",
    )

    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            FallenIcon(icon = AppIcon.Check, modifier = Modifier.size(14.dp), tint = OnPrimary)
        }
    }
}
