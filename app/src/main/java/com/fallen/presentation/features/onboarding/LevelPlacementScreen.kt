package com.fallen.presentation.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.Danger
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Green
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.OnPrimary
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.SurfaceLow
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.Warning
import com.fallen.presentation.components.White
import kotlinx.coroutines.launch

@Composable
internal fun LevelPlacementFlow(
    owner: String,
    selectedTopicIds: List<String>,
    selectedTopicLabels: List<String>,
    speech: SpeechPlayer,
    profileStore: LearnerProfileStore,
    placementRepository: PlacementRepository,
    standalone: Boolean = false,
    onBack: () -> Unit,
    onFinished: () -> Unit,
) {
    val controller = remember(owner, selectedTopicIds, profileStore, placementRepository) {
        LevelPlacementController(owner, selectedTopicIds, profileStore, placementRepository)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    val startPlacement: () -> Unit = {
        scope.launch { controller.startPlacementTestAsync() }
    }
    val confirmManual: () -> Unit = {
        scope.launch {
            if (controller.confirmSelfSelectedLevelAsync() != null) onFinished()
        }
    }
    val submitTest: () -> Unit = {
        scope.launch { controller.submitTestAsync() }
    }
    val confirmResult: () -> Unit = {
        scope.launch {
            if (controller.confirmPlacementResultAsync() != null) onFinished()
        }
    }
    val retryError: () -> Unit = {
        when (uiState.errorAction) {
            PlacementErrorAction.CONFIRM_MANUAL -> confirmManual()
            PlacementErrorAction.SUBMIT_TEST -> submitTest()
            PlacementErrorAction.CONFIRM_RESULT -> confirmResult()
            PlacementErrorAction.START_TEST, null -> startPlacement()
        }
    }

    DisposableEffect(speech) {
        onDispose { speech.stop() }
    }
    LaunchedEffect(uiState.step, uiState.questionIndex) {
        speech.stop()
    }

    BackHandler {
        when (uiState.step) {
            LevelFlowStep.CHOOSE_PATH -> onBack()
            LevelFlowStep.TAKING_TEST -> controller.requestExitTest()
            LevelFlowStep.TEST_RESULT -> controller.chooseLevelManuallyFromResult()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper)
            .safeDrawingPadding(),
    ) {
        AnimatedContent(
            targetState = uiState.step,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(220)) + slideInHorizontally { it / 12 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally { -it / 12 })
                }
            },
            label = "level_placement_step",
        ) { step ->
            when (step) {
                LevelFlowStep.CHOOSE_PATH -> LevelChoiceScreen(
                    uiState = uiState,
                    selectedTopicLabels = selectedTopicLabels,
                    standalone = standalone,
                    onBack = onBack,
                    onSelectLevel = controller::selectLevel,
                    onStartPlacement = startPlacement,
                    onConfirmManual = confirmManual,
                    onRetryError = retryError,
                )
                LevelFlowStep.TAKING_TEST -> PlacementTestScreen(
                    uiState = uiState,
                    speech = speech,
                    onSelectOption = controller::selectOption,
                    onSelectDontKnow = controller::selectDontKnow,
                    onPrevious = controller::previousQuestion,
                    onNext = controller::nextQuestion,
                    onSubmit = submitTest,
                    onRequestExit = controller::requestExitTest,
                    onDismissExit = controller::dismissExitTest,
                    onConfirmExit = controller::confirmExitTest,
                )
                LevelFlowStep.TEST_RESULT -> uiState.result?.let { result ->
                    PlacementResultScreen(
                        result = result,
                        loading = uiState.loading,
                        error = uiState.error,
                        onRetryError = retryError,
                        onFinish = confirmResult,
                        onRetake = startPlacement,
                        onChooseManually = controller::chooseLevelManuallyFromResult,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelChoiceScreen(
    uiState: LevelPlacementUiState,
    selectedTopicLabels: List<String>,
    standalone: Boolean,
    onBack: () -> Unit,
    onSelectLevel: (CefrLevel) -> Unit,
    onStartPlacement: () -> Unit,
    onConfirmManual: () -> Unit,
    onRetryError: () -> Unit,
) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

    Column(Modifier.fillMaxSize().testTag("onboarding_level_step")) {
        Header(
            title = if (standalone) "Trình độ & Xếp lớp" else "Chọn trình độ",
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
                    text = "CHƯA CHẮC TRÌNH ĐỘ?",
                    color = Primary,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = "Làm bài xếp lớp (~10 phút)",
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Kiểm tra Từ vựng trong ngữ cảnh, Đọc hiểu và Nghe hiểu (A1–B1) để gợi ý trình độ và kỹ năng cần ưu tiên.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlineButton(
                    label = "Làm bài xếp lớp",
                    modifier = Modifier.testTag("level_start_placement"),
                    enabled = !uiState.loading,
                    loading = uiState.loading,
                    onClick = onStartPlacement,
                )
            }

            uiState.error?.let { message ->
                ErrorText(message = message, retry = onRetryError)
            }

            SectionHeading("Hoặc tự chọn trình độ khởi điểm")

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
                label = "Lưu trình độ & Bắt đầu",
                modifier = Modifier.testTag("level_confirm_manual"),
                enabled = uiState.selectedLevel != null && !uiState.loading,
                loading = uiState.loading,
                onClick = onConfirmManual,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlacementTestScreen(
    uiState: LevelPlacementUiState,
    speech: SpeechPlayer,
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
            var audioError by remember(targetQuestion.id) { mutableStateOf<String?>(null) }
            var activeSpeed by remember(targetQuestion.id) { mutableStateOf<PlacementAudioSpeed?>(null) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(if (reduceMotion) snap() else spring())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(label = targetQuestion.skill.titleVi, tone = StatusTone.INFO)
                    targetQuestion.targetWord?.let { target ->
                        StatusPill(label = "Từ cần hiểu: $target", tone = StatusTone.NEUTRAL)
                    }
                }

                targetQuestion.passage?.let { passage ->
                    FallenCard(color = SurfaceLow) {
                        Text(
                            text = "Đoạn văn",
                            color = Primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = passage,
                            color = Ink,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }

                targetQuestion.audioText?.let { audioText ->
                    PlacementAudioCard(
                        question = targetQuestion,
                        audioText = audioText,
                        speech = speech,
                        activeSpeed = activeSpeed,
                        audioError = audioError,
                        onSelectSpeed = { activeSpeed = it },
                        onAudioError = { err ->
                            if (err != null) activeSpeed = null
                            audioError = err
                        },
                    )
                }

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

                    if (uiState.testPack?.isRemoteGraded == true) {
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

                uiState.error?.let { message ->
                    ErrorText(message, retry = onSubmit)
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
                    enabled = !uiState.loading,
                    onClick = onPrevious,
                )
            }
            if (isLast) {
                ActionButton(
                    label = "Nộp bài",
                    modifier = Modifier.weight(1f).testTag("placement_submit"),
                    enabled = uiState.canSubmitTest && !uiState.loading,
                    loading = uiState.loading,
                    onClick = onSubmit,
                )
            } else {
                ActionButton(
                    label = "Câu tiếp theo",
                    modifier = Modifier.weight(1f).testTag("placement_next"),
                    enabled = chosen != null && !uiState.loading,
                    onClick = onNext,
                )
            }
        }
    }

    if (uiState.confirmExitTest) {
        AlertDialog(
            onDismissRequest = onDismissExit,
            title = { Text("Thoát bài xếp lớp?", color = Ink) },
            text = { Text("Kết quả bài làm hiện tại sẽ không được lưu.", color = Muted) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmExit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("placement_confirm_exit"),
                ) {
                    Text("Thoát", color = Danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissExit,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Tiếp tục", color = Ink)
                }
            },
        )
    }
}

private enum class PlacementAudioSpeed(val label: String, val icon: AppIcon, val testTag: String) {
    NORMAL("Nghe 1×", AppIcon.Audio, "placement_listen_normal"),
    SLOW("Nghe 0,75×", AppIcon.Speed, "placement_listen_slow"),
}

@Composable
private fun PlacementAudioCard(
    question: PlacementQuestion,
    audioText: String,
    speech: SpeechPlayer,
    activeSpeed: PlacementAudioSpeed?,
    audioError: String?,
    onSelectSpeed: (PlacementAudioSpeed) -> Unit,
    onAudioError: (String?) -> Unit,
) {
    FallenCard(color = Tint) {
        Text(
            text = "Nghe đoạn âm thanh rồi chọn đáp án đúng.",
            color = Ink,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlacementAudioSpeed.entries.forEach { speed ->
                AudioSpeedButton(
                    label = speed.label,
                    icon = speed.icon,
                    active = activeSpeed == speed,
                    testTag = speed.testTag,
                    onClick = {
                        onAudioError(null)
                        onSelectSpeed(speed)
                        speech.speak(
                            Word(question.id, 1, audioText, speechText = audioText),
                            british = true,
                            slow = speed == PlacementAudioSpeed.SLOW,
                            onError = onAudioError,
                        )
                    },
                )
            }
        }
        audioError?.let { message ->
            StatusBanner(
                message = message,
                modifier = Modifier.testTag("placement_audio_error"),
                tone = StatusTone.ERROR,
            )
        }
    }
}

@Composable
private fun RowScope.AudioSpeedButton(
    label: String,
    icon: AppIcon,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) Primary else Rule),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (active) White else Tint,
            contentColor = Primary,
        ),
    ) {
        FallenIcon(icon, Modifier.size(18.dp), tint = Primary)
        Spacer(Modifier.width(6.dp))
        Text(label, color = Primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlacementResultScreen(
    result: PlacementResult,
    loading: Boolean,
    error: String?,
    onRetryError: () -> Unit,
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

            FallenCard {
                SectionHeading("Điểm theo kỹ năng")
                result.skillScores.forEach { (skill, score) ->
                    val isPriority = skill in result.prioritySkills
                    val barColor = when {
                        isPriority -> Warning
                        score >= 70 -> Green
                        else -> Primary
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(skill.titleVi, color = Ink, style = MaterialTheme.typography.bodyLarge)
                                if (isPriority) {
                                    StatusPill(label = "Ưu tiên ôn", tone = StatusTone.WARNING)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$score%",
                                color = barColor,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (score / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = barColor,
                            trackColor = Rule,
                        )
                    }
                }
            }

            FallenCard {
                SectionHeading("Phần cần ưu tiên")
                if (result.prioritySkills.isEmpty()) {
                    StatusBanner(
                        message = "Các kỹ năng đều đạt kết quả tốt. Bạn sẵn sàng bắt đầu lộ trình phù hợp.",
                        tone = StatusTone.SUCCESS,
                        icon = AppIcon.Check,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        result.prioritySkills.forEach { skill ->
                            StatusPill(
                                label = skill.titleVi,
                                tone = StatusTone.WARNING,
                                icon = AppIcon.Warning,
                            )
                        }
                    }
                }
            }

            error?.let { message ->
                ErrorText(message = message, retry = onRetryError)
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
                enabled = !loading,
                loading = loading,
                onClick = onFinish,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlineButton(
                    label = "Làm lại",
                    modifier = Modifier.weight(1f).testTag("placement_retake"),
                    enabled = !loading,
                    onClick = onRetake,
                )
                OutlineButton(
                    label = "Tự chọn mức",
                    modifier = Modifier.weight(1f).testTag("placement_choose_manually"),
                    enabled = !loading,
                    onClick = onChooseManually,
                )
            }
        }
    }
}

@Composable
private fun SelectableOptionCard(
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
private fun SelectionIndicator(selected: Boolean) {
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
