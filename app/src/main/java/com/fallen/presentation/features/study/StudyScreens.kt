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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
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
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
        Flashcard(word, uiState, viewModel, Modifier.fillMaxWidth().heightIn(max = 520.dp).fillMaxHeight().testTag("study_card"))
    }
    Column(Modifier.fillMaxWidth().background(White).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton(if (uiState.flipped) "Lật về mặt trước" else "Lật thẻ", modifier = Modifier.testTag("flip_card"), leadingIcon = "e6f2b.svg", onClick = viewModel::flip)
        val canRate = uiState.flipped && !uiState.busy && !uiState.conflict && !uiState.awaitingResult
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RatingButton("Chưa nhớ", canRate && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.NOT_REMEMBERED), remembered = false, modifier = Modifier.weight(1f).testTag("rate_not_remembered")) { viewModel.rate(RatingChoice.NOT_REMEMBERED) }
            RatingButton("Đã nhớ", canRate && (uiState.pendingRating == null || uiState.pendingRating.choice == RatingChoice.REMEMBERED), remembered = true, modifier = Modifier.weight(1f).testTag("rate_remembered")) { viewModel.rate(RatingChoice.REMEMBERED) }
        }
        uiState.pendingRating?.let { if (uiState.error != null && !uiState.conflict) Text("Thử lại đánh giá", Modifier.clickable { viewModel.retryRating() }, color = Primary, fontSize = 13.sp) }
        if (uiState.awaitingResult && uiState.error != null) Text("Thử lại kết thúc buổi học", Modifier.clickable { viewModel.endSession() }, color = Primary, fontSize = 13.sp)
        if (uiState.conflict) Text("Kết thúc buổi này và tải lại danh sách", Modifier.clickable { viewModel.resolveConflict() }, color = Primary, fontSize = 13.sp)
        uiState.notice?.let { Text(it, color = Green, fontSize = 12.sp) }
        uiState.error?.let { Text(it, color = Color(0xFFAE3542), fontSize = 12.sp) }
        uiState.audioError?.let { Text("Phát âm: $it", color = Color(0xFFAE3542), fontSize = 12.sp) }
    }
}

@Composable internal fun Flashcard(word: Word, uiState: LearningUiState, viewModel: LearningViewModel, modifier: Modifier = Modifier) {
    var drag by remember(word.id) { mutableFloatStateOf(0f) }
    Column(
        modifier.border(1.dp, Rule, RoundedCornerShape(16.dp)).background(White, RoundedCornerShape(16.dp))
            .pointerInput(word.id, uiState.flipped, uiState.busy) {
                detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> drag += amount }, onDragEnd = {
                    if (uiState.flipped && !uiState.busy && kotlin.math.abs(drag) > 80f) viewModel.rate(if (drag < 0) RatingChoice.NOT_REMEMBERED else RatingChoice.REMEMBERED)
                    drag = 0f
                })
            }.clickable { viewModel.flip() }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!uiState.flipped && word.image != null) Asset(word.image, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)), word.spelling, ContentScale.Crop)
            Text(word.spelling, color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Medium)
            Text(word.phonetic, color = Ink, fontSize = 14.sp)
            if (uiState.flipped) {
                word.meanings.forEachIndexed { i, meaning -> MeaningCard(meaning, i + 1) }
            } else {
                word.meanings.firstOrNull()?.example?.takeIf { it.isNotBlank() }?.let { example ->
                    Column(Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(8.dp)).padding(12.dp)) {
                        Text("Ví dụ", color = Ink, fontSize = 12.sp)
                        Text(example, color = Ink, fontSize = 16.sp, lineHeight = 24.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(Primary).clickable { viewModel.speak(word, uiState.britishAccent) }, contentAlignment = Alignment.Center) { Asset("1256d.svg", Modifier.size(24.dp), "Phát âm") }
            Text(if (uiState.flipped) "← Chưa nhớ · Đã nhớ →" else "Chạm thẻ để xem nghĩa", Modifier.weight(1f), color = Ink, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
