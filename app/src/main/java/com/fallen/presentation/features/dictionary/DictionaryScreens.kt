package com.fallen.presentation.features.dictionary

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*

@Composable internal fun SearchInput(value: String, onValueChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).border(1.dp, Rule, Radius).background(White, Radius).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Asset("da93a.svg", Modifier.size(24.dp), "Tìm kiếm")
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Nhập từ cần tra", color = Muted, fontSize = 14.sp)
            BasicTextField(value, onValueChange, Modifier.fillMaxWidth().testTag("search_input"), singleLine = true, textStyle = TextStyle(color = Ink, fontSize = 16.sp))
        }
        if (value.isNotEmpty()) Box(Modifier.size(44.dp).clickable { onValueChange("") }, contentAlignment = Alignment.Center) { Asset("86ca5.svg", Modifier.size(20.dp), "Xóa") }
    }
}

@Composable internal fun ColumnScope.SearchScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    Header("Tra cứu")
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(16.dp))
        SearchInput(uiState.query, viewModel::setQuery)
        Spacer(Modifier.height(20.dp))
        if (uiState.query.isBlank()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tra gần đây", Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                if (uiState.history.isNotEmpty()) Text("Xóa lịch sử", Modifier.clickable { viewModel.askClearHistory() }, color = Primary, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            if (!uiState.historyLoaded && uiState.error == null) CenterLoading()
            else if (uiState.history.isEmpty() && uiState.error == null) EmptyState("Chưa có từ đã tra", "Tìm một từ để bắt đầu.")
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(uiState.history, key = { it.id }) { word -> WordRow(word, word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(word, LearningPage.SEARCH) }) } }
        } else {
            Text("Kết quả tra cứu", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            if (uiState.searching && uiState.searchItems.isEmpty()) CenterLoading()
            if (!uiState.searching && uiState.searchItems.isEmpty() && uiState.error == null) EmptyState("Không tìm thấy từ", "Thử một cách viết khác.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.searchItems, key = { it.id }) { word -> WordRow(word, word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(word, LearningPage.SEARCH) }) }
                if (uiState.searchCursor != null) item { OutlineButton(if (uiState.searching) "Đang tải..." else "Xem thêm", onClick = viewModel::moreSearch) }
            }
        }
        uiState.error?.let { ErrorText(it) { viewModel.setQuery(uiState.query) } }
    }
}

@Composable internal fun ColumnScope.DetailScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val word = uiState.word ?: return
    Header("Chi tiết mục từ", viewModel::back)
    if (uiState.wordUnavailable) {
        Column(Modifier.weight(1f).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            EmptyState("Mục từ không còn khả dụng", "Bạn có thể tra cứu lại để tìm bản mới nhất.")
            ActionButton("Tra cứu lại", onClick = { viewModel.navigate(LearningPage.SEARCH); viewModel.setQuery(word.spelling) })
        }
        return
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(word.spelling, Modifier.weight(1f), color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Medium)
            Box(Modifier.size(44.dp).border(1.dp, Rule, RoundedCornerShape(22.dp)).clickable { viewModel.saveWord(word) }.testTag("save_word"), contentAlignment = Alignment.Center) { Asset(if (word.id in uiState.savedWordIds) "50b0a.svg" else "48eb4.svg", Modifier.size(24.dp), if (word.id in uiState.savedWordIds) "Đã lưu" else "Lưu từ") }
        }
        Text(word.phonetic, color = Ink, fontSize = 14.sp)
        Pronunciation(word, viewModel, uiState.britishAccent)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nghĩa của từ", Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("${word.meanings.size} nghĩa", color = Ink, fontSize = 12.sp)
        }
        word.meanings.forEachIndexed { i, meaning -> MeaningCard(meaning, i + 1) }
        Text("Từ liên quan", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(ConnectionType.SYNONYM to "Đồng nghĩa", ConnectionType.ANTONYM to "Trái nghĩa", ConnectionType.COLLOCATION to "Cụm từ", ConnectionType.WORD_FAMILY to "Họ từ").forEach { (type, label) ->
                Column(Modifier.clickable { viewModel.loadConnections(type) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Asset(when (type) { ConnectionType.SYNONYM -> "d4149.svg"; ConnectionType.ANTONYM -> "11597.svg"; ConnectionType.COLLOCATION -> "8c851.svg"; ConnectionType.WORD_FAMILY -> "9a108.svg" }, Modifier.size(24.dp), label)
                    Text(label, color = if (uiState.relation == type) Primary else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        uiState.connections.forEach { connection -> WordRow(connection.word, connection.word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(connection.word, LearningPage.DETAIL) }) }
        if (uiState.connectionsLoading) CenterLoading()
        else if (uiState.connections.isEmpty() && uiState.error == null) Text("Chưa có từ liên quan.", color = Muted, fontSize = 14.sp)
        uiState.error?.let { ErrorText(it) { viewModel.openWord(word, uiState.previousPage) } }
        uiState.notice?.let { Text(it, color = Green, fontSize = 14.sp) }
        uiState.audioError?.let { Text("Phát âm: $it", color = Color(0xFFAE3542), fontSize = 13.sp) }
    }
}

@Composable internal fun Pronunciation(word: Word, viewModel: LearningViewModel, british: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).height(48.dp).clip(Radius).background(Tint), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(Radius).background(if (british) Primary else Tint).clickable { viewModel.selectAccent(word, true) }, contentAlignment = Alignment.Center) { Text("UK", color = if (british) White else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            Box(Modifier.weight(1f).fillMaxHeight().clip(Radius).background(if (!british) Primary else Tint).clickable { viewModel.selectAccent(word, false) }, contentAlignment = Alignment.Center) { Text("US", color = if (!british) White else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
        PronounceButton("1×", Modifier.weight(1f)) { viewModel.speak(word, british) }
        PronounceButton("0,75×", Modifier.weight(1f)) { viewModel.speak(word, british, true) }
    }
}
@Composable internal fun PronounceButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.height(48.dp).border(1.dp, Rule, Radius).background(White, Radius).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Asset("57071.svg", Modifier.size(20.dp), "Nghe")
        Text(label, color = Primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}


@Composable internal fun QuickLearningPopup(uiState: LearningUiState, viewModel: LearningViewModel, onClose: () -> Unit, onSignIn: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Color(0x88000000)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).clip(RoundedCornerShape(16.dp)).background(White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("fallEN · Tra nhanh", Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("×", Modifier.clickable(onClick = onClose).padding(8.dp), color = Primary, fontSize = 22.sp)
                }
                SearchInput(uiState.query, viewModel::setQuery)
                val word = uiState.word
                if (uiState.wordUnavailable) EmptyState("Mục từ không còn khả dụng", "Hãy thử tra cứu một từ khác.")
                else if (word != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(word.spelling, Modifier.weight(1f), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        OutlineButton(if (word.id in uiState.savedWordIds) "Đã lưu" else "Lưu từ", Modifier.width(104.dp).testTag("save_word"), onClick = { viewModel.saveWord(word) })
                    }
                    Text(word.phonetic, color = Ink, fontSize = 13.sp)
                    Pronunciation(word, viewModel, uiState.britishAccent)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        word.meanings.forEachIndexed { i, meaning -> Text("${(i + 1).toString().padStart(2, '0')} · ${partOfSpeechLabel(meaning.partOfSpeech)} — ${meaning.text}", color = Ink, fontSize = 14.sp, lineHeight = 21.sp) }
                        uiState.searchItems.filter { it.id != word.id }.forEach { other -> WordRow(other, other.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(other) }) }
                    }
                } else if (uiState.error != null) ErrorText(uiState.error) { viewModel.setQuery(uiState.query) }
                else if (uiState.searching || uiState.searchItems.isNotEmpty()) CenterLoading()
                else if (uiState.query.isBlank()) EmptyState("Tra nhanh", "Nhập từ để xem nghĩa và phát âm.")
                else EmptyState("Không tìm thấy từ", "Thử nhập cách viết khác.")
                uiState.notice?.let { Text(it, color = Green, fontSize = 13.sp) }
            }
        }
    }
}
