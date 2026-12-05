package com.fallen.presentation.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.ErrorText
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
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.Tint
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
        when (uiState.step) {
            LevelFlowStep.CHOOSE_PATH -> LevelChoiceScreen(
                uiState = uiState,
                selectedTopicLabels = selectedTopicLabels,
                standalone = standalone,
                onBack = onBack,
                onSelectLevel = controller::selectLevel,
                onStartPlacement = { scope.launch { controller.startPlacementTestAsync() } },
                onConfirmManual = {
                    scope.launch {
                        if (controller.confirmSelfSelectedLevelAsync() != null) onFinished()
                    }
                },
            )
            LevelFlowStep.TAKING_TEST -> PlacementTestScreen(
                uiState = uiState,
                speech = speech,
                onSelectOption = controller::selectOption,
                onSelectDontKnow = controller::selectDontKnow,
                onPrevious = controller::previousQuestion,
                onNext = controller::nextQuestion,
                onSubmit = { scope.launch { controller.submitTestAsync() } },
                onRequestExit = controller::requestExitTest,
                onDismissExit = controller::dismissExitTest,
                onConfirmExit = controller::confirmExitTest,
            )
            LevelFlowStep.TEST_RESULT -> uiState.result?.let { result ->
                PlacementResultScreen(
                    result = result,
                    loading = uiState.loading,
                    onFinish = {
                        scope.launch {
                            if (controller.confirmPlacementResultAsync() != null) onFinished()
                        }
                    },
                    onRetake = { scope.launch { controller.startPlacementTestAsync() } },
                    onChooseManually = controller::chooseLevelManuallyFromResult,
                )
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
) {
    Column(Modifier.fillMaxSize().testTag("onboarding_level_step")) {
        Header(
            title = if (standalone) "Trình độ & Xếp lớp" else "Bước 2/2 · Trình độ",
            back = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (selectedTopicLabels.isNotEmpty()) {
                FallenCard(color = Tint) {
                    Text(
                        text = "Sở thích đã chọn (${selectedTopicLabels.size})",
                        color = Primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        selectedTopicLabels.forEach { label ->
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
                    if (!standalone) {
                        OutlineButton(
                            label = "Chỉnh lại sở thích",
                            modifier = Modifier.testTag("onboarding_back_to_interests"),
                            onClick = onBack,
                        )
                    }
                }
            } else if (!standalone) {
                OutlineButton(
                    label = "Chỉnh lại sở thích",
                    modifier = Modifier.testTag("onboarding_back_to_interests"),
                    onClick = onBack,
                )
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
                    onClick = onStartPlacement,
                )
                if (uiState.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }

            SectionHeading("Hoặc tự chọn trình độ khởi điểm")

            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CefrLevel.entries.forEach { level ->
                    val selected = uiState.selectedLevel == level
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) Tint else White,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Primary else Rule),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelectLevel(level) },
                            )
                            .testTag("level_option_${level.code}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                onClick = onConfirmManual,
            )
        }
    }
}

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
    var audioError by remember(question.id) { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().testTag("placement_test_screen")) {
        Header(
            title = "Bài xếp lớp · ${uiState.questionIndex + 1}/${uiState.totalQuestions}",
            back = onRequestExit,
        )

        LinearProgressIndicator(
            progress = { (uiState.questionIndex + 1f) / uiState.totalQuestions.coerceAtLeast(1) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = Primary,
            trackColor = Rule,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Tint,
            ) {
                Text(
                    text = question.skill.titleVi,
                    color = Primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            question.passage?.let { passage ->
                FallenCard(color = Tint) {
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

            question.audioText?.let { audioText ->
                PlacementAudioCard(
                    question = question,
                    audioText = audioText,
                    speech = speech,
                    audioError = audioError,
                    onAudioError = { audioError = it },
                )
            }

            question.targetWord?.let { target ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = White,
                    border = BorderStroke(1.dp, Primary.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = "Từ cần hiểu: $target",
                        color = Primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Text(
                text = question.prompt,
                color = Ink,
                style = MaterialTheme.typography.titleMedium,
            )

            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                question.options.forEachIndexed { index, optionText ->
                    val selected = chosen == index
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) Tint else White,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Primary else Rule),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelectOption(question.id, index) },
                            )
                            .testTag("placement_option_$index"),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                }

                if (uiState.testPack?.isRemoteGraded == true) {
                    val dontKnowSelected = chosen == DONT_KNOW_OPTION_INDEX
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (dontKnowSelected) Tint else White,
                        border = BorderStroke(if (dontKnowSelected) 2.dp else 1.dp, if (dontKnowSelected) Primary else Rule),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = dontKnowSelected,
                                role = Role.RadioButton,
                                onClick = { onSelectDontKnow(question.id) },
                            )
                            .testTag("placement_option_dont_know"),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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

            if (uiState.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            uiState.error?.let { message ->
                ErrorText(message, retry = onSubmit)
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
                    enabled = uiState.canSubmitTest && !uiState.loading,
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
            title = { Text("Thoát bài xếp lớp?", color = Ink) },
            text = { Text("Kết quả bài làm hiện tại sẽ không được lưu.", color = Muted) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmExit,
                    modifier = Modifier.testTag("placement_confirm_exit"),
                ) {
                    Text("Thoát", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissExit) {
                    Text("Tiếp tục", color = Ink)
                }
            },
        )
    }
}

@Composable
private fun PlacementAudioCard(
    question: PlacementQuestion,
    audioText: String,
    speech: SpeechPlayer,
    audioError: String?,
    onAudioError: (String?) -> Unit,
) {
    val preferredBritishAccent = LocalStudyPreferences.current.britishAccent
    fun availableAccent() = when {
        speech.configuration(preferredBritishAccent, false) != null -> preferredBritishAccent
        speech.configuration(!preferredBritishAccent, false) != null -> !preferredBritishAccent
        else -> preferredBritishAccent
    }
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
            OutlinedButton(
                onClick = {
                    onAudioError(null)
                    speech.speak(
                        Word(question.id, 1, audioText, speechText = audioText),
                        british = availableAccent(),
                        slow = false,
                        onError = onAudioError,
                    )
                },
                modifier = Modifier.weight(1f).testTag("placement_listen_normal"),
            ) {
                FallenIcon(AppIcon.Audio, Modifier.size(18.dp), tint = Primary)
                Spacer(Modifier.width(6.dp))
                Text("Nghe 1×", color = Primary)
            }
            OutlinedButton(
                onClick = {
                    onAudioError(null)
                    speech.speak(
                        Word(question.id, 1, audioText, speechText = audioText),
                        british = availableAccent(),
                        slow = true,
                        onError = onAudioError,
                    )
                },
                modifier = Modifier.weight(1f).testTag("placement_listen_slow"),
            ) {
                FallenIcon(AppIcon.Speed, Modifier.size(18.dp), tint = Primary)
                Spacer(Modifier.width(6.dp))
                Text("Nghe 0,75×", color = Primary)
            }
        }
        audioError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlacementResultScreen(
    result: PlacementResult,
    loading: Boolean,
    onFinish: () -> Unit,
    onRetake: () -> Unit,
    onChooseManually: () -> Unit,
) {
    Column(Modifier.fillMaxSize().testTag("placement_result_screen")) {
        Header("Kết quả xếp lớp", back = onChooseManually)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FallenCard(color = Tint) {
                FallenIcon(AppIcon.Check, Modifier.size(30.dp), tint = Primary)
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
                Text(
                    text = "Phiên bản đề: ${result.version}",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (result.levelCorrectCounts.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        result.levelCorrectCounts.forEach { (level, correctCount) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(skill.titleVi, color = Ink, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "$score%",
                            color = Primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            FallenCard {
                SectionHeading("Phần cần ưu tiên")
                if (result.prioritySkills.isEmpty()) {
                    Text(
                        text = "Các kỹ năng đều đạt kết quả tốt.",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        result.prioritySkills.forEach { skill ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Tint,
                                border = BorderStroke(1.dp, Primary.copy(alpha = 0.4f)),
                            ) {
                                Text(
                                    text = skill.titleVi,
                                    color = Primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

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
                onClick = onFinish,
            )
            OutlineButton(
                label = "Làm lại bài xếp lớp",
                modifier = Modifier.testTag("placement_retake"),
                onClick = onRetake,
            )
            TextButton(
                onClick = onChooseManually,
                modifier = Modifier.fillMaxWidth().testTag("placement_choose_manually"),
            ) {
                Text("Tự chọn mức khác", color = Primary)
            }
        }
    }
}

@Composable
private fun SelectionIndicator(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) Primary else White)
            .border(1.5.dp, if (selected) Primary else Rule, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            FallenIcon(icon = AppIcon.Check, modifier = Modifier.size(14.dp), tint = OnPrimary)
        }
    }
}
