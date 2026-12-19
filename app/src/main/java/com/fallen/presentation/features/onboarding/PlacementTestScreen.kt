package com.fallen.presentation.features.onboarding

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.PlacementResult
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Header
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlacementTestScreen(
    uiState: LevelPlacementUiState,
    onSelectOption: (String, Int) -> Unit,
    onSelectDontKnow: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSubmit: () -> Unit,
    onRequestExit: () -> Unit,
    onDismissExit: () -> Unit,
    onConfirmExit: () -> Unit,
) {
    val question = uiState.currentQuestion ?: return
    val chosen = uiState.answers[question.id]
    val isLast = uiState.questionIndex >= uiState.totalQuestions - 1
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val targetProgress = (uiState.questionIndex + 1f) / uiState.totalQuestions.coerceAtLeast(1)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "placement_test_progress",
    )

    Column(Modifier.fillMaxSize().testTag("placement_test_screen")) {
        Header(
            title = "Bài xếp lớp",
            back = onRequestExit,
            subtitle = "Câu ${uiState.questionIndex + 1}/${uiState.totalQuestions} · Đã chọn ${uiState.answeredCount}/${uiState.totalQuestions}",
            compact = true,
        )

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(6.dp)
                .clip(CircleShape),
            color = Primary,
            trackColor = Rule,
        )

        AnimatedContent(
            targetState = question,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentKey = { it.id },
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(180))) togetherWith (fadeOut(tween(120)))
                }
            },
            label = "placement_question_content",
        ) { targetQuestion ->
            val questionChosen = uiState.answers[targetQuestion.id]

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(if (reduceMotion) snap() else spring())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StatusPill(label = "Từ cần hiểu: ${targetQuestion.targetWord}", tone = StatusTone.INFO)

                Text(
                    text = targetQuestion.prompt,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                )

                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    targetQuestion.options.forEachIndexed { index, optionText ->
                        val selected = questionChosen == index
                        SelectableOptionCard(
                            selected = selected,
                            onClick = { onSelectOption(targetQuestion.id, index) },
                            modifier = Modifier.testTag("placement_option_$index"),
                        ) {
                            SelectionIndicator(selected = selected)
                            Text(
                                text = optionText,
                                color = Ink,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    val dontKnowSelected = questionChosen == DONT_KNOW_OPTION_INDEX
                    SelectableOptionCard(
                        selected = dontKnowSelected,
                        onClick = { onSelectDontKnow(targetQuestion.id) },
                        modifier = Modifier.testTag("placement_option_dont_know"),
                    ) {
                        SelectionIndicator(selected = dontKnowSelected)
                        Text(
                            text = "Không biết",
                            color = Muted,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = Rule)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Paper)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.questionIndex > 0) {
                OutlineButton(
                    label = "Câu trước",
                    modifier = Modifier.weight(1f).testTag("placement_prev"),
                    onClick = onPrevious,
                )
            }
            if (isLast) {
                ActionButton(
                    label = "Nộp bài",
                    modifier = Modifier.weight(1f).testTag("placement_submit"),
                    enabled = uiState.canSubmitTest,
                    onClick = onSubmit,
                )
            } else {
                ActionButton(
                    label = "Câu tiếp theo",
                    modifier = Modifier.weight(1f).testTag("placement_next"),
                    enabled = chosen != null,
                    onClick = onNext,
                )
            }
        }
    }

    if (uiState.confirmExitTest) {
        AlertDialog(
            onDismissRequest = onDismissExit,
            title = { Text(stringResource(R.string.thoat_bai_xep_lop_question), color = Ink) },
            text = { Text(stringResource(R.string.ket_qua_bai_lam_hien_tai), color = Muted) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmExit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("placement_confirm_exit"),
                ) {
                    Text(stringResource(R.string.thoat), color = Danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissExit,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.tiep_tuc), color = Ink)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlacementResultScreen(
    result: PlacementResult,
    onFinish: () -> Unit,
    onRetake: () -> Unit,
    onChooseManually: () -> Unit,
) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    Column(Modifier.fillMaxSize().testTag("placement_result_screen")) {
        Header(
            title = "Kết quả xếp lớp",
            back = onChooseManually,
            subtitle = "Đánh giá trình độ đầu vào",
            compact = true,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .animateContentSize(if (reduceMotion) snap() else spring())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FallenCard(color = Tint) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FallenIcon(AppIcon.Check, Modifier.size(28.dp), tint = Primary)
                    StatusPill(
                        label = "Trình độ gợi ý · ${result.level.code}",
                        tone = StatusTone.INFO,
                    )
                }
                Text(
                    text = result.level.titleVi,
                    color = Ink,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "Đúng ${result.totalCorrect}/${result.totalQuestions} câu (${result.scorePercent}%)",
                    color = Primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = result.level.descriptionVi,
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (result.levelCorrectCounts.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        result.levelCorrectCounts.forEach { (level, correctCount) ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = White,
                                border = BorderStroke(1.dp, Rule),
                            ) {
                                Text(
                                    text = "${level.code}: $correctCount câu đúng",
                                    color = Ink,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Rule)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Paper)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ActionButton(
                label = "Bắt đầu học ở mức ${result.level.code}",
                modifier = Modifier.testTag("placement_finish"),
                onClick = onFinish,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlineButton(
                    label = "Làm lại",
                    modifier = Modifier.weight(1f).testTag("placement_retake"),
                    onClick = onRetake,
                )
                OutlineButton(
                    label = "Tự chọn mức",
                    modifier = Modifier.weight(1f).testTag("placement_choose_manually"),
                    onClick = onChooseManually,
                )
            }
        }
    }
}
