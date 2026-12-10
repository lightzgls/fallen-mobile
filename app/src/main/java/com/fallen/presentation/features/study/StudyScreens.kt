package com.fallen.presentation.features.study

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.*
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*
import kotlinx.coroutines.launch

@Composable
internal fun ColumnScope.StudyScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val session = uiState.session ?: return
    val motion = remember(session.id, session.words.getOrNull(uiState.studyIndex)?.id, uiState.studyIndex) {
        FlashcardMotionController()
    }
    CompositionLocalProvider(LocalFlashcardMotionController provides motion) {
        StudyContent(
            uiState = uiState,
            motion = motion,
            onBack = viewModel::back,
            onAskEnd = viewModel::askEnd,
            onToggleAutoRead = viewModel::setAutoRead,
            onFlip = viewModel::flip,
            onRetryRating = viewModel::retryRating,
            onEndSession = viewModel::endSession,
            onResolveConflict = viewModel::resolveConflict,
            onRetryTopicWords = viewModel::retryTopicWords,
            deckContent = { deckModifier ->
                FlashcardDeck(uiState, viewModel, deckModifier)
            },
        )
    }
}

@Composable
internal fun ColumnScope.StudyContent(
    uiState: LearningUiState,
    motion: FlashcardMotionController,
    onBack: () -> Unit,
    onAskEnd: () -> Unit,
    onToggleAutoRead: (Boolean) -> Unit,
    onFlip: () -> Unit,
    onRetryRating: () -> Unit,
    onEndSession: () -> Unit,
    onResolveConflict: () -> Unit,
    onRetryTopicWords: () -> Unit,
    deckContent: @Composable (Modifier) -> Unit,
) {
    val session = uiState.session ?: return
    val word = session.words.getOrNull(uiState.studyIndex)
    val prefs = LocalStudyPreferences.current
    val reduceMotion = prefs.reduceMotion
    val haptics = LocalHapticFeedback.current
    var options by rememberSaveable(session.id) { mutableStateOf(false) }

    Header(
        title = if (session.srs) "Ôn tập · Bước 1/2" else "Thẻ từ",
        back = onBack,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onAskEnd,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("stop_study"),
                ) {
                    Text("Dừng", color = Primary, style = MaterialTheme.typography.labelLarge)
                }
                if (!session.srs) {
                    Box {
                        IconButton(
                            onClick = { options = true },
                            modifier = Modifier.size(48.dp).testTag("study_options"),
                        ) {
                            FallenIcon(AppIcon.Settings, description = "Tùy chọn buổi học", tint = Muted)
                        }
                        DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                            DropdownMenuItem(
                                text = { Text("Tự đọc từ mới") },
                                onClick = { onToggleAutoRead(!uiState.autoRead) },
                                trailingIcon = {
                                    Switch(
                                        checked = uiState.autoRead,
                                        onCheckedChange = onToggleAutoRead,
                                        modifier = Modifier.testTag("auto_read"),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
    )

    val totalCards = session.words.size.coerceAtLeast(1)
    val progressTarget = if (session.source.isTopic) {
        (uiState.studyIndex.toFloat() / totalCards).coerceIn(0f, 1f)
    } else {
        ((uiState.studyIndex + 1f) / totalCards).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = if (reduceMotion) snap() else tween(240),
        label = "study_progress",
    )

    if (session.source.isTopic) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Đã học ${uiState.studyIndex} thẻ",
                    color = Muted,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    "${session.words.size} thẻ trong phiên",
                    modifier = Modifier.testTag("topic_session_size"),
                    color = Primary,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = Primary,
                trackColor = Rule,
            )
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Thẻ ${uiState.studyIndex + 1} trên ${session.words.size}" },
                color = Primary,
                trackColor = Rule,
            )
            Text(
                "${uiState.studyIndex + 1} / ${session.words.size}",
                color = Muted,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    if (word == null) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            FallenCard(color = SurfaceLow) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.loadingTopicWords || uiState.busy) {
                        CircularProgressIndicator(color = Primary)
                        Text(
                            if (uiState.awaitingResult) "Đang lưu kết quả" else "Đang tìm từ tiếp theo",
                            color = Muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (uiState.awaitingResult) {
                        ErrorText(uiState.error ?: "Chưa lưu được kết quả buổi học.", onEndSession)
                    } else {
                        Text(
                            if (uiState.topicWordsError == null) "Chưa có thêm từ phù hợp" else "Chưa tải được từ tiếp theo",
                            color = Ink,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        OutlineButton("Tải lại gợi ý", onClick = onRetryTopicWords)
                    }
                }
            }
        }
        return
    }

    Box(
        Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        deckContent(Modifier.fillMaxWidth().heightIn(max = 520.dp).fillMaxHeight())
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val canFlip = !motion.isLocked && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        fun triggerFlip() {
            if (prefs.haptics) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onFlip()
        }
        // Keep control zone height constant before and after reveal so the card deck never jumps.
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!uiState.revealedOnce) {
                Text(
                    "Chạm vào thẻ để lật xem nghĩa",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            } else {
                TextButton(
                    onClick = ::triggerFlip,
                    enabled = canFlip,
                    modifier = Modifier.align(Alignment.CenterEnd).heightIn(min = 48.dp).testTag("flip_card"),
                ) {
                    Text(
                        if (uiState.flipped) "Xem mặt trước" else "Lật thẻ",
                        color = Muted,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        val canRate = uiState.revealedOnce && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!uiState.revealedOnce) {
                ActionButton(
                    "Xem nghĩa",
                    modifier = Modifier.testTag("flip_card"),
                    enabled = canFlip,
                    onClick = ::triggerFlip,
                )
            } else {
                val notRememberedAllowed = uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.NOT_REMEMBERED
                val rememberedAllowed = uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.REMEMBERED
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RatingButton(
                        label = "Chưa nhớ",
                        enabled = canRate && motion.isEligible && !motion.isLocked && notRememberedAllowed,
                        remembered = false,
                        modifier = Modifier.weight(1f).testTag("rate_not_remembered"),
                        preserveActiveColors = canRate && !motion.isLocked && notRememberedAllowed,
                    ) { motion.request(RatingChoice.NOT_REMEMBERED) }
                    RatingButton(
                        label = "Đã nhớ",
                        enabled = canRate && motion.isEligible && !motion.isLocked && rememberedAllowed,
                        remembered = true,
                        modifier = Modifier.weight(1f).testTag("rate_remembered"),
                        preserveActiveColors = canRate && !motion.isLocked && rememberedAllowed,
                    ) { motion.request(RatingChoice.REMEMBERED) }
                }
            }
        }

        when {
            uiState.conflict -> StatusBanner(
                message = uiState.error ?: "Dữ liệu học đã thay đổi.",
                tone = StatusTone.ERROR,
                actionLabel = "Kết thúc buổi này và tải lại danh sách",
                onAction = onResolveConflict,
                modifier = Modifier.testTag("study_conflict_banner"),
            )
            uiState.awaitingResult && uiState.error != null -> StatusBanner(
                message = uiState.error,
                tone = StatusTone.ERROR,
                actionLabel = "Thử lại kết thúc buổi học",
                onAction = onEndSession,
                modifier = Modifier.testTag("study_end_error_banner"),
            )
            uiState.pendingRating != null && uiState.error != null -> StatusBanner(
                message = uiState.error,
                tone = StatusTone.ERROR,
                actionLabel = "Thử lại đánh giá",
                onAction = onRetryRating,
                modifier = Modifier.testTag("study_rating_error_banner"),
            )
            uiState.error != null -> StatusBanner(
                message = uiState.error,
                tone = StatusTone.ERROR,
                modifier = Modifier.testTag("study_error_banner"),
            )
        }
        uiState.notice?.let {
            StatusBanner(
                message = it,
                tone = StatusTone.SUCCESS,
                modifier = Modifier.testTag("study_notice_banner"),
            )
        }
        uiState.audioError?.let {
            StatusBanner(
                message = "Phát âm: $it",
                tone = StatusTone.WARNING,
                modifier = Modifier.testTag("study_audio_error_banner"),
            )
        }
    }
}

internal val LocalFlashcardMotionController = compositionLocalOf<FlashcardMotionController> { error("Flashcard motion controller missing") }

@Composable
internal fun Flashcard(
    word: Word,
    uiState: LearningUiState,
    viewModel: LearningViewModel,
    frontColor: Color,
    modifier: Modifier = Modifier,
    reserveBookmarkSpace: Boolean = false,
) {
    val motion = LocalFlashcardMotionController.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val prefs = LocalStudyPreferences.current
    val reduceMotion = prefs.reduceMotion
    val haptics = LocalHapticFeedback.current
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
            offsetX.animateTo(
                direction * maxOf(cardSize.width.toFloat() * 1.35f, with(density) { 220.dp.toPx() }),
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            )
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
    LaunchedEffect(swipeDirection, isDragging) {
        if (isDragging && swipeDirection != null && prefs.haptics) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val frame = if (swipeDirection == null) Rule else ratingColors(swipeDirection == RatingChoice.REMEMBERED).content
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
        modifier
            .onSizeChanged { cardSize = it }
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
            Modifier
                .matchParentSize()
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
                .clip(shape)
                .background(if (faceIsBack) White else frontColor)
                .border(if (swipeDirection == null) 1.dp else 2.dp, frame, shape)
                .clickable(
                    enabled = canFlip,
                    role = Role.Button,
                    onClickLabel = if (faceIsBack) "Xem mặt trước" else "Xem nghĩa",
                ) {
                    if (prefs.haptics) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    viewModel.flip()
                }
                .padding(start = 20.dp, end = 20.dp, top = if (reserveBookmarkSpace) 56.dp else 16.dp, bottom = 16.dp),
        ) {
            FlashcardFace(
                word,
                uiState,
                viewModel,
                faceIsBack,
                Modifier.fillMaxSize().graphicsLayer { rotationY = if (faceIsBack) 180f else 0f },
            )
        }
        if (preview != null) {
            SwipeFeedback(preview, swipeDirection != null, Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
        }
    }
}

@Composable
private fun SwipeFeedback(choice: RatingChoice, ready: Boolean, modifier: Modifier) {
    val remembered = choice == RatingChoice.REMEMBERED
    val colors = ratingColors(remembered)
    val label = if (remembered) "Đã nhớ" else "Chưa nhớ"
    Surface(
        modifier.testTag("study_swipe_feedback"),
        shape = MaterialTheme.shapes.medium,
        color = colors.container,
        contentColor = colors.content,
        border = BorderStroke(1.dp, colors.content.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FallenIcon(
                if (remembered) AppIcon.Check else AppIcon.History,
                Modifier.size(16.dp),
                tint = colors.content,
            )
            Text(
                if (ready) "Thả để chấm · $label" else label,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
