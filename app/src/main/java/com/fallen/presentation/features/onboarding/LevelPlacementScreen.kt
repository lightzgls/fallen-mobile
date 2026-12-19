package com.fallen.presentation.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.presentation.theme.Paper

@Composable
internal fun LevelPlacementFlow(
    owner: String,
    selectedTopicIds: List<String>,
    selectedTopicLabels: List<String>,
    profileStore: LearnerProfileStore,
    standalone: Boolean = false,
    onBack: () -> Unit,
    onFinished: () -> Unit,
) {
    val controller = remember(owner, selectedTopicIds, profileStore) {
        LevelPlacementController(owner, selectedTopicIds, profileStore)
    }
    val uiState by controller.state.collectAsStateWithLifecycle()
    val reduceMotion = LocalStudyPreferences.current.reduceMotion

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
                    onStartPlacement = controller::startPlacementTest,
                    onConfirmManual = { if (controller.confirmSelfSelectedLevel() != null) onFinished() },
                )
                LevelFlowStep.TAKING_TEST -> PlacementTestScreen(
                    uiState = uiState,
                    onSelectOption = controller::selectOption,
                    onSelectDontKnow = controller::selectDontKnow,
                    onPrevious = controller::previousQuestion,
                    onNext = controller::nextQuestion,
                    onSubmit = { controller.submitTest() },
                    onRequestExit = controller::requestExitTest,
                    onDismissExit = controller::dismissExitTest,
                    onConfirmExit = controller::confirmExitTest,
                )
                LevelFlowStep.TEST_RESULT -> uiState.result?.let { result ->
                    PlacementResultScreen(
                        result = result,
                        onFinish = { if (controller.confirmPlacementResult() != null) onFinished() },
                        onRetake = controller::retakeTest,
                        onChooseManually = controller::chooseLevelManuallyFromResult,
                    )
                }
            }
        }
    }
}
