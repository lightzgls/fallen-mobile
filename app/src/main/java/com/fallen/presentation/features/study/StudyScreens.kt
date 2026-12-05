package com.fallen.presentation.features.study

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.presentation.components.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.fallen.presentation.features.learning.*

@Composable internal fun ColumnScope.StudyScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val session = uiState.session ?: return
    val word = session.words.getOrNull(uiState.studyIndex)
    var options by rememberSaveable(session.id) { mutableStateOf(false) }
    Header(if (session.srs) "Ôn tập · Bước 1/2" else "Thẻ từ", viewModel::back, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = viewModel::askEnd, modifier = Modifier.testTag("stop_study")) { Text("Dừng", color = Primary) }
            if (!session.srs) Box {
                TextButton(onClick = { options = true }, modifier = Modifier.testTag("study_options").semantics { contentDescription = "Tùy chọn buổi học" }) { FallenIcon(AppIcon.Settings, tint = Muted) }
                DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                    DropdownMenuItem(text = { Text("Tự đọc từ mới") },
                        onClick = { viewModel.setAutoRead(!uiState.autoRead) },
                        trailingIcon = { Switch(checked = uiState.autoRead, onCheckedChange = { viewModel.setAutoRead(it) }, modifier = Modifier.testTag("auto_read")) })
                }
            }
        }
    })
    if (session.source.isTopic) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Đã học ${uiState.studyIndex} thẻ", color = Muted, fontSize = 12.sp)
            Text(
                "${session.words.size} thẻ trong phiên",
                modifier = Modifier.testTag("topic_session_size"),
                color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    } else Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).height(3.dp).background(Rule)) {
            Box(Modifier.fillMaxWidth((uiState.studyIndex + 1f) / session.words.size.coerceAtLeast(1)).height(3.dp).background(Primary))
        }
        Text("${uiState.studyIndex + 1} / ${session.words.size}", color = Muted, fontSize = 12.sp)
    }
    if (word == null) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uiState.loadingTopicWords || uiState.busy) {
                    CircularProgressIndicator()
                    Text(if (uiState.awaitingResult) "Đang lưu kết quả" else "Đang tìm từ tiếp theo", color = Muted)
                } else if (uiState.awaitingResult) {
                    ErrorText(uiState.error ?: "Chưa lưu được kết quả buổi học.", viewModel::endSession)
                } else {
                    Text(
                        if (uiState.topicWordsError == null) "Chưa có thêm từ phù hợp" else "Chưa tải được từ tiếp theo",
                        color = Ink, style = MaterialTheme.typography.titleMedium,
                    )
                    OutlineButton("Tải lại gợi ý", onClick = viewModel::retryTopicWords)
                }
            }
        }
        return
    }
    val motion = remember(session.id, word.id, uiState.studyIndex) { FlashcardMotionController() }
    CompositionLocalProvider(LocalFlashcardMotionController provides motion) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
        FlashcardDeck(uiState, viewModel, Modifier.fillMaxWidth().heightIn(max = 520.dp).fillMaxHeight())
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val canFlip = !motion.isLocked && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        if (!uiState.revealedOnce) {
            ActionButton("Xem nghĩa", modifier = Modifier.testTag("flip_card"), enabled = canFlip, onClick = viewModel::flip)
        } else {
            TextButton(onClick = viewModel::flip, enabled = canFlip, modifier = Modifier.align(Alignment.End).testTag("flip_card")) {
                Text(if (uiState.flipped) "Xem mặt trước" else "Lật thẻ", color = Muted)
            }
        }
        val canRate = uiState.revealedOnce && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        if (uiState.revealedOnce) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RatingButton("Chưa nhớ", canRate && motion.isEligible && !motion.isLocked && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.NOT_REMEMBERED), remembered = false, modifier = Modifier.weight(1f).testTag("rate_not_remembered")) { motion.request(RatingChoice.NOT_REMEMBERED) }
            RatingButton("Đã nhớ", canRate && motion.isEligible && !motion.isLocked && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.REMEMBERED), remembered = true, modifier = Modifier.weight(1f).testTag("rate_remembered")) { motion.request(RatingChoice.REMEMBERED) }
        }
        uiState.pendingRating?.let { if (uiState.error != null && !uiState.conflict) Text("Thử lại đánh giá", Modifier.clickable { viewModel.retryRating() }, color = Primary, fontSize = 13.sp) }
        if (uiState.awaitingResult && uiState.error != null) Text("Thử lại kết thúc buổi học", Modifier.clickable { viewModel.endSession() }, color = Primary, fontSize = 13.sp)
        if (uiState.conflict) Text("Kết thúc buổi này và tải lại danh sách", Modifier.clickable { viewModel.resolveConflict() }, color = Primary, fontSize = 13.sp)
        uiState.notice?.let { Text(it, color = Green, fontSize = 12.sp) }
        uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        uiState.audioError?.let { Text("Phát âm: $it", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
    }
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
    val colors = ratingColors(remembered)
    val label = if (remembered) "Đã nhớ" else "Chưa nhớ"
    Surface(
        modifier.testTag("study_swipe_feedback"),
        shape = MaterialTheme.shapes.medium,
        color = colors.container,
        contentColor = colors.content,
        shadowElevation = 2.dp,
    ) {
        Text(
            if (ready) "Thả để chấm · $label" else label,
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable internal fun ColumnScope.ResultScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val result = uiState.result ?: return
    val topicStudy = uiState.session?.source?.isTopic == true
    val recommended = uiState.session?.id?.let(viewModel::isRecommendedSession) == true
    if (!topicStudy && !recommended && viewModel.reviewPractice == null && uiState.session?.srs != true) {
        StandardResultScreen(uiState, viewModel)
        return
    }
    Header("Kết quả", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        FallenCard(color = Tint) {
            FallenIcon(AppIcon.Check, Modifier.size(32.dp), tint = Primary)
            Text(
                if (topicStudy || recommended) "Đã học ${result.rated} thẻ" else "Đã ôn ${result.rated} / ${result.planned} từ",
                color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 30.sp, lineHeight = 38.sp,
            )
            Text("${result.remembered} Đã nhớ · ${result.notRemembered} Chưa nhớ", color = Primary, fontSize = 16.sp)
            Text("Tiến độ đã được lưu.", color = Muted, fontSize = 14.sp)
        }
        val practice = viewModel.reviewPractice?.result()
        if (practice != null) FallenCard {
            Text(practice.mode.title, color = Ink, fontWeight = FontWeight.SemiBold)
            Text("${practice.correct}/${practice.total} từ đúng lần đầu", color = Primary)
            if (practice.answered < practice.total) {
                Text("${practice.total - practice.answered} từ chưa trả lời", color = Muted)
            }
        }
        val needsReview = (result.forgottenWordIds + practice?.needsPractice.orEmpty()).distinct()
        if (needsReview.isNotEmpty()) SectionHeading("Cần ôn thêm")
        needsReview.forEach { id ->
            val word = uiState.session?.words?.find { it.id == id }
            val label = if (id in result.forgottenWordIds) "Chưa nhớ" else "Luyện lại"
            if (word != null) WordRow(word, "$label · Xem chi tiết", onClick = { viewModel.openWord(word, LearningPage.RESULT) })
        }
    }
    Box(Modifier.fillMaxWidth().padding(24.dp)) {
        ActionButton(
            if (topicStudy) "Về chủ đề" else "Về hôm nay",
            modifier = Modifier.testTag("results_done"),
            onClick = { if (topicStudy) viewModel.back() else viewModel.navigate(LearningPage.TODAY) },
        )
    }
}
