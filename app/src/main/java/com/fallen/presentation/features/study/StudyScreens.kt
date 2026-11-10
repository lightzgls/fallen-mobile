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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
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
import com.fallen.presentation.features.learning.*

@Composable internal fun ColumnScope.StudyScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val session = uiState.session ?: return
    val word = session.words.getOrNull(uiState.studyIndex) ?: return
    Header("Thẻ ghi nhớ", viewModel::back, trailing = { Text("Ⅱ  Dừng", Modifier.clip(RoundedCornerShape(24.dp)).background(Tint).clickable { viewModel.askEnd() }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("stop_study"), color = Primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) })
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(if (session.srs) "Ôn từ đến hạn" else uiState.deck?.name ?: "Kho từ của bạn", Modifier.weight(1f), color = Ink, fontSize = 12.sp)
            Text("${(uiState.studyIndex + 1).toString().padStart(2, '0')} / ${session.words.size.toString().padStart(2, '0')}", color = Ink, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(Rule)) { Box(Modifier.fillMaxWidth((uiState.studyIndex + 1f) / session.words.size.coerceAtLeast(1)).height(2.dp).background(Primary)) }
    }
    if (!session.srs) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tự đọc từ mới", Modifier.weight(1f), color = Muted, fontSize = 12.sp)
        Text(if (uiState.autoRead) "Bật" else "Tắt", Modifier.clickable { viewModel.setAutoRead(!uiState.autoRead) }.padding(8.dp).testTag("auto_read"), color = Primary, fontSize = 12.sp)
    }
    val motion = remember(session.id, word.id, uiState.studyIndex) { FlashcardMotionController() }
    CompositionLocalProvider(LocalFlashcardMotionController provides motion) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
        key(session.id, word.id, uiState.studyIndex) {
            Flashcard(word, uiState, viewModel, Modifier.fillMaxWidth().heightIn(max = 520.dp).fillMaxHeight().testTag("study_card"))
        }
    }
    Column(Modifier.fillMaxWidth().background(White).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton(if (uiState.flipped) "Lật về mặt trước" else "Lật thẻ", modifier = Modifier.testTag("flip_card"), leadingIcon = "e6f2b.svg") {
            if (!motion.isLocked && !uiState.busy && !uiState.conflict && !uiState.awaitingResult) viewModel.flip()
        }
        val canRate = uiState.flipped && uiState.revealedOnce && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RatingButton("Chưa nhớ", canRate && motion.isEligible && !motion.isLocked && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.NOT_REMEMBERED), remembered = false, modifier = Modifier.weight(1f).testTag("rate_not_remembered")) { motion.request(RatingChoice.NOT_REMEMBERED) }
            RatingButton("Đã nhớ", canRate && motion.isEligible && !motion.isLocked && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.REMEMBERED), remembered = true, modifier = Modifier.weight(1f).testTag("rate_remembered")) { motion.request(RatingChoice.REMEMBERED) }
        }
        uiState.pendingRating?.let { if (uiState.error != null && !uiState.conflict) Text("Thử lại đánh giá", Modifier.clickable { viewModel.retryRating() }, color = Primary, fontSize = 13.sp) }
        if (uiState.awaitingResult && uiState.error != null) Text("Thử lại kết thúc buổi học", Modifier.clickable { viewModel.endSession() }, color = Primary, fontSize = 13.sp)
        if (uiState.conflict) Text("Kết thúc buổi này và tải lại danh sách", Modifier.clickable { viewModel.resolveConflict() }, color = Primary, fontSize = 13.sp)
        uiState.notice?.let { Text(it, color = Green, fontSize = 12.sp) }
        uiState.error?.let { Text(it, color = Color(0xFFAE3542), fontSize = 12.sp) }
        uiState.audioError?.let { Text("Phát âm: $it", color = Color(0xFFAE3542), fontSize = 12.sp) }
    }
    }
}

private val LocalFlashcardMotionController = compositionLocalOf<FlashcardMotionController> { error("Flashcard motion controller missing") }

@Composable internal fun Flashcard(word: Word, uiState: LearningUiState, viewModel: LearningViewModel, modifier: Modifier = Modifier) {
    val motion = LocalFlashcardMotionController.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val offsetX = remember(word.id, uiState.studyIndex) { Animatable(0f) }
    val flipAngle = remember(word.id, uiState.studyIndex) { Animatable(0f) }
    var dragDistance by remember(word.id, uiState.studyIndex) { mutableFloatStateOf(0f) }
    var cardSize by remember(word.id, uiState.studyIndex) { mutableStateOf(IntSize.Zero) }
    var settledFlipState by remember(word.id, uiState.studyIndex) { mutableStateOf<Boolean?>(null) }
    val canRate = uiState.flipped && uiState.revealedOnce && !uiState.busy && !uiState.conflict && !uiState.awaitingResult &&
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
            offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            motion.release()
        }
    }
    val swipeThreshold = with(density) { 96.dp.toPx() }
    val tiltDegrees = if (cardSize.width == 0) 0f else (offsetX.value / cardSize.width * 9f).coerceIn(-9f, 9f)
    val faceIsBack = flipAngle.value >= 90f
    val faceWord = word
    Column(
        modifier.onSizeChanged { cardSize = it }
            .graphicsLayer {
                translationX = offsetX.value
                rotationZ = tiltDegrees
                rotationY = flipAngle.value
                cameraDistance = 12 * density.density
            }
            .border(1.dp, Rule, RoundedCornerShape(16.dp)).background(White, RoundedCornerShape(16.dp))
            .pointerInput(word.id, uiState.studyIndex, uiState.flipped, faceIsBack, canRate, swipeThreshold) {
                detectHorizontalDragGestures(onHorizontalDrag = { _, amount ->
                    if (!motion.isLocked && motion.isEligible && !motion.awaitingViewModel) {
                        // The parent is rotated 180° on its back face, so pointer-local X reverses.
                        val visualAmount = if (faceIsBack) -amount else amount
                        dragDistance += visualAmount
                        scope.launch { offsetX.snapTo(dragDistance) }
                    }
                }, onDragEnd = {
                    val choice = ratingForSwipe(dragDistance, swipeThreshold, motion.isEligible && !motion.isLocked)
                    if (choice != null) motion.request(choice)
                    else scope.launch { offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
                    dragDistance = 0f
                }, onDragCancel = {
                    scope.launch { offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
                    dragDistance = 0f
                })
            }.clickable { if (!motion.isLocked && !uiState.busy && !uiState.conflict && !uiState.awaitingResult) viewModel.flip() }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).graphicsLayer { rotationY = if (faceIsBack) 180f else 0f }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!faceIsBack && faceWord.image != null) Asset(faceWord.image, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)), faceWord.spelling, ContentScale.Crop)
            Text(faceWord.spelling, color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Medium)
            Text(faceWord.phonetic, color = Ink, fontSize = 14.sp)
            if (faceIsBack) {
                faceWord.meanings.forEachIndexed { i, meaning -> MeaningCard(meaning, i + 1) }
            } else {
                faceWord.meanings.firstOrNull()?.example?.takeIf { it.isNotBlank() }?.let { example ->
                    Column(Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(8.dp)).padding(12.dp)) {
                        Text("Ví dụ", color = Ink, fontSize = 12.sp)
                        Text(example, color = Ink, fontSize = 16.sp, lineHeight = 24.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().graphicsLayer { rotationY = if (faceIsBack) 180f else 0f }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(Primary).clickable { viewModel.speak(word, uiState.britishAccent) }, contentAlignment = Alignment.Center) { Asset("1256d.svg", Modifier.size(24.dp), "Phát âm") }
            Text(if (faceIsBack) "← Chưa nhớ · Đã nhớ →" else "Chạm thẻ để xem nghĩa", Modifier.weight(1f), color = Ink, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Box(Modifier.size(44.dp).border(1.dp, Rule, RoundedCornerShape(22.dp)).clickable { viewModel.saveWord(word, "FLASHCARD") }, contentAlignment = Alignment.Center) { Asset(if (word.id in uiState.savedWordIds) "50b0a.svg" else "48eb4.svg", Modifier.size(24.dp), if (word.id in uiState.savedWordIds) "Đã lưu" else "Lưu từ") }
        }
    }
}

@Composable internal fun ColumnScope.ResultScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val result = uiState.result ?: return
    Header(if (uiState.session?.srs == true) "Kết quả ôn SRS" else "Kết quả học", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(if (uiState.session?.srs == true) "KHO TỪ CÁ NHÂN" else uiState.deck?.name?.uppercase() ?: "KHO TỪ CÁ NHÂN", color = Muted, fontSize = 12.sp)
        Text("Đã ôn ${result.rated} / ${result.planned} từ", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text("${result.rated}", color = Ink, fontSize = 28.sp)
        Text("từ đã ôn và lưu", color = Muted, fontSize = 14.sp)
        Text("${result.remembered} Đã nhớ · ${result.notRemembered} Chưa nhớ", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("Lịch ôn chỉ cập nhật cho những đánh giá đã lưu.", Modifier.fillMaxWidth().background(Color(0xFFE7F4EC)).padding(16.dp), color = Green, fontSize = 14.sp)
        Text("Những từ Chưa nhớ", color = Ink, fontSize = 16.sp)
        result.forgottenWordIds.forEach { id ->
            val word = uiState.session?.words?.find { it.id == id }
            if (word != null) WordRow(word, "Chưa nhớ · Xem chi tiết", onClick = { viewModel.openWord(word, LearningPage.RESULT) })
        }
    }
    Box(Modifier.fillMaxWidth().padding(24.dp)) { ActionButton("← Về hôm nay", modifier = Modifier.testTag("results_done"), onClick = { viewModel.navigate(LearningPage.TODAY) }) }
}
