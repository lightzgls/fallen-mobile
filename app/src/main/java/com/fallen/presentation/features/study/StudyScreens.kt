package com.fallen.presentation.features.study

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import com.fallen.domain.model.*
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.presentation.components.*

@Composable
internal fun ColumnScope.StudyScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val session = uiState.session ?: return
    val word = session.words.getOrNull(uiState.studyIndex) ?: return
    var options by rememberSaveable(session.id) { mutableStateOf(false) }
    Header(if (session.srs) "Ôn tập" else "Thẻ từ", viewModel::back, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = viewModel::askEnd, modifier = Modifier.testTag("stop_study")) {
                Text("Dừng", color = Primary)
            }
            if (!session.srs) Box {
                androidx.compose.material3.IconButton(onClick = { options = true }, modifier = Modifier.testTag("study_options")) {
                    FallenIcon(AppIcon.Settings, description = "Tùy chọn buổi học", tint = Muted)
                }
                DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                    DropdownMenuItem(
                        text = { Text("Tự đọc từ mới") },
                        onClick = { viewModel.setAutoRead(!uiState.autoRead) },
                        trailingIcon = {
                            Switch(checked = uiState.autoRead, onCheckedChange = viewModel::setAutoRead,
                                modifier = Modifier.testTag("auto_read"))
                        },
                    )
                }
            }
        }
    })
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (uiState.flipped) "Nghĩa và ví dụ" else if (session.srs) "Tự nhớ nghĩa" else "Học từ trong ngữ cảnh", Modifier.weight(1f),
                color = Ink, style = MaterialTheme.typography.titleSmall)
            Text("${uiState.studyIndex + 1} / ${session.words.size}", color = Muted, style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(
            progress = { (uiState.studyIndex + 1f) / session.words.size },
            modifier = Modifier.fillMaxWidth(),
            color = if (session.srs) Green else Primary,
            trackColor = if (session.srs) SuccessSurface else Tint,
        )
    }

    val motion = remember(session.id, word.id, uiState.studyIndex) { FlashcardMotionController() }
    val cardHeight = if (LocalDensity.current.fontScale >= 1.3f) 520.dp else 432.dp
    CompositionLocalProvider(LocalFlashcardMotionController provides motion) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            FlashcardDeck(uiState, viewModel, Modifier.fillMaxWidth().heightIn(max = cardHeight).fillMaxHeight())
            if (uiState.busy || motion.awaitingViewModel && uiState.error == null) {
                Surface(shape = MaterialTheme.shapes.medium, color = White, shadowElevation = 3.dp) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Primary, strokeWidth = 2.dp)
                        Text(if (uiState.awaitingResult) "Đang lưu kết quả" else "Đang lưu", color = Ink,
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        StudyActions(uiState, viewModel)
    }
}

@Composable
private fun StudyActions(state: LearningUiState, model: LearningViewModel) {
    val motion = LocalFlashcardMotionController.current
    val canFlip = !motion.isLocked && !state.busy && !state.conflict && !state.awaitingResult
    val failure = state.error
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            when {
                state.conflict -> StudyRetry("Tải lại danh sách", model::resolveConflict)
                state.awaitingResult && failure != null -> StudyRetry("Thử lại kết thúc buổi học", model::endSession)
                state.pendingRating != null && failure != null -> StudyRetry("Thử lại đánh giá", model::retryRating)
                state.revealedOnce -> TextButton(onClick = model::flip, enabled = canFlip, modifier = Modifier.testTag("flip_card")) {
                    Text(if (state.flipped) "Xem mặt trước" else "Lật thẻ")
                }
                else -> Unit
            }
        }
        if (!state.revealedOnce) {
            ActionButton("Xem nghĩa", Modifier.testTag("flip_card"), enabled = canFlip, onClick = model::flip)
        } else {
            val canRate = !state.busy && !state.conflict && !state.awaitingResult && motion.isEligible && !motion.isLocked
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RatingButton("Chưa nhớ", canRate && (state.pendingRating == null || state.pendingRating.choice == RatingChoice.NOT_REMEMBERED),
                    remembered = false, modifier = Modifier.weight(1f).testTag("rate_not_remembered")) {
                    motion.request(RatingChoice.NOT_REMEMBERED)
                }
                RatingButton("Đã nhớ", canRate && (state.pendingRating == null || state.pendingRating.choice == RatingChoice.REMEMBERED),
                    remembered = true, modifier = Modifier.weight(1f).testTag("rate_remembered")) {
                    motion.request(RatingChoice.REMEMBERED)
                }
            }
        }
        state.notice?.let { Text(it, color = Primary, style = MaterialTheme.typography.bodySmall) }
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        state.audioError?.let { Text("Phát âm: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun StudyRetry(label: String, onRetry: () -> Unit) {
    TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(label, color = Primary)
    }
}

private val LocalFlashcardMotionController = compositionLocalOf<FlashcardMotionController> { error("Flashcard motion controller missing") }

@Composable internal fun Flashcard(
    word: Word,
    uiState: LearningUiState,
    viewModel: LearningViewModel,
    frontColor: Color,
    modifier: Modifier = Modifier,
) {
    val motion = LocalFlashcardMotionController.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val offsetX = remember(word.id, uiState.studyIndex) { Animatable(0f) }
    val flipAngle = remember(word.id, uiState.studyIndex) { Animatable(0f) }
    var dragDistance by remember(word.id, uiState.studyIndex) { mutableFloatStateOf(0f) }
    var isDragging by remember(word.id, uiState.studyIndex) { mutableStateOf(false) }
    var cardSize by remember(word.id, uiState.studyIndex) { mutableStateOf(IntSize.Zero) }
    var settledFlipState by remember(word.id, uiState.studyIndex) { mutableStateOf<Boolean?>(null) }
    val canRate = uiState.revealedOnce && !uiState.busy && !uiState.conflict && !uiState.awaitingResult &&
        (uiState.pendingRating == null || uiState.error != null)
    val flipSettledForCurrentTarget = settledFlipState == uiState.flipped
    SideEffect { motion.updateEligibility(canRate && flipSettledForCurrentTarget, uiState.pendingRating?.choice) }

    LaunchedEffect(uiState.flipped, word.id, uiState.studyIndex, reduceMotion) {
        settledFlipState = null
        flipAngle.animateTo(if (uiState.flipped) 180f else 0f, animationSpec = tween(if (reduceMotion) 0 else 360))
        settledFlipState = uiState.flipped
    }
    LaunchedEffect(motion, motion.requested, uiState.busy, uiState.error, uiState.studyIndex) {
        val choice = motion.requested ?: return@LaunchedEffect
        if (uiState.busy) return@LaunchedEffect
        if (!motion.beginAnimation()) return@LaunchedEffect
        val direction = if (choice == RatingChoice.NOT_REMEMBERED) -1f else 1f
        if (!reduceMotion) {
            offsetX.animateTo(direction * maxOf(cardSize.width.toFloat() * 1.35f, with(density) { 220.dp.toPx() }), spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
        }
        motion.consume(choice)
        viewModel.rate(choice)
        // The next card is keyed independently. For failures the ViewModel keeps the same card;
        // busy/error changes below restore it and release the gate for a retry.
    }
    LaunchedEffect(uiState.busy, uiState.error, motion.awaitingViewModel, uiState.studyIndex, motion) {
        if (motion.shouldRestoreAfterResponse(uiState.busy, uiState.error)) {
            if (reduceMotion) offsetX.snapTo(0f)
            else offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            motion.release()
        }
    }
    val swipeThreshold = with(density) { 96.dp.toPx() }
    val visualOffset = if (isDragging) dragDistance else offsetX.value
    val tiltDegrees = if (reduceMotion || cardSize.width == 0) 0f else (visualOffset / cardSize.width * 9f).coerceIn(-9f, 9f)
    val faceIsBack = flipAngle.value >= 90f
    val shape = MaterialTheme.shapes.extraLarge
    val preview = ratingForSwipe(dragDistance, with(density) { 16.dp.toPx() }, isDragging && motion.isEligible && !motion.isLocked)
        ?.takeIf { uiState.pendingRating == null || uiState.pendingRating.choice == it }
    val swipeDirection = ratingForSwipe(visualOffset, swipeThreshold, motion.isEligible)
        ?.takeIf { uiState.pendingRating == null || uiState.pendingRating.choice == it }
    val colors = MaterialTheme.colorScheme
    val frame = when (swipeDirection) {
        RatingChoice.REMEMBERED -> Green
        RatingChoice.NOT_REMEMBERED -> colors.tertiary
        null -> colors.outlineVariant
    }
    val canFlip = !motion.isLocked && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
    fun finishDrag(cancelled: Boolean) {
        if (!isDragging) return
        val releasedOffset = dragDistance
        val choice = if (cancelled) null else ratingForSwipe(releasedOffset, swipeThreshold, motion.isEligible && !motion.isLocked)
        scope.launch {
            offsetX.snapTo(releasedOffset)
            isDragging = false
            dragDistance = 0f
            if (choice == null || !motion.request(choice)) {
                if (reduceMotion) offsetX.snapTo(0f)
                else offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }
    // Keep touch coordinates outside the translating/rotating card. In particular, the
    // back face must not reverse the direction of a physical left/right swipe.
    Box(
        modifier.onSizeChanged { cardSize = it }
            .pointerInput(word.id, uiState.studyIndex, swipeThreshold) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        if (!motion.isLocked && motion.isEligible && !motion.awaitingViewModel) {
                            dragDistance = offsetX.value
                            isDragging = true
                            scope.launch { offsetX.stop() }
                        }
                    },
                    onHorizontalDrag = { change, amount ->
                        if (isDragging && !motion.isLocked && motion.isEligible) {
                            change.consume()
                            dragDistance += amount
                        }
                    },
                    onDragEnd = { finishDrag(cancelled = false) },
                    onDragCancel = { finishDrag(cancelled = true) },
                )
            },
    ) {
        Column(
            Modifier.matchParentSize()
                .graphicsLayer {
                    translationX = visualOffset
                    rotationZ = tiltDegrees
                }
                .graphicsLayer {
                    rotationY = flipAngle.value
                    cameraDistance = 12 * density.density
                }
                .testTag("study_card_surface")
                .shadow(5.dp, shape)
                .clip(shape).background(if (faceIsBack) White else frontColor)
                .border(if (swipeDirection == null) 1.dp else 2.dp, frame, shape)
                .clickable(enabled = canFlip, role = Role.Button,
                    onClickLabel = if (faceIsBack) "Xem mặt trước" else "Xem nghĩa", onClick = viewModel::flip)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            FlashcardFace(word, uiState, viewModel, faceIsBack,
                Modifier.fillMaxSize().graphicsLayer { rotationY = if (faceIsBack) 180f else 0f })
        }
        if (preview != null) {
            SwipeFeedback(preview, swipeDirection != null, Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
        }
    }
}

@Composable
private fun SwipeFeedback(choice: RatingChoice, ready: Boolean, modifier: Modifier) {
    val remembered = choice == RatingChoice.REMEMBERED
    val colors = MaterialTheme.colorScheme
    val label = if (remembered) "Đã nhớ" else "Chưa nhớ"
    Surface(
        modifier.testTag("study_swipe_feedback"),
        shape = MaterialTheme.shapes.medium,
        color = if (remembered) SuccessSurface else colors.tertiaryContainer,
        contentColor = if (remembered) Green else colors.onTertiaryContainer,
        shadowElevation = 2.dp,
    ) {
        Text(
            if (ready) "Thả để chấm · $label" else label,
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
