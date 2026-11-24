package com.fallen.presentation.features.vocabulary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.SavedWord
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.SolidColor

@Composable internal fun ColumnScope.SavedScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val canStudy = !uiState.busy && (uiState.savedCount?.let { it > 0 } ?: uiState.saved.any { it.available })
    val empty = uiState.savedLoaded && uiState.savedCount == 0
    val count = uiState.due?.items?.size
    val filtered = remember(uiState.saved, query) {
        val q = query.trim()
        if (q.isBlank()) uiState.saved else uiState.saved.filter { saved ->
            saved.word?.let { word -> word.spelling.contains(q, true) || word.meanings.any { it.text.contains(q, true) } } == true
        }
    }
    LaunchedEffect(query, uiState.savedCursor, uiState.busy, uiState.error) {
        if (query.isNotBlank() && uiState.savedCursor != null && !uiState.busy && uiState.error == null) viewModel.moreSaved()
    }
    Header("Đã lưu")
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        item {
            Text(uiState.savedCount?.let { "$it từ đã lưu" } ?: "Từ đã lưu", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            if (empty) {
                FallenCard(color = Tint) {
                    Text("KHO TỪ CỦA BẠN", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Bắt đầu kho từ của bạn", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("Lưu từ khi tra cứu để học lại tại đây.", color = Muted, fontSize = 14.sp)
                    ActionButton("Tra cứu từ", onClick = { viewModel.navigate(LearningPage.SEARCH) })
                }
            } else if (uiState.savedLoaded) {
                FallenCard(color = Tint) {
                    Text("ÔN TẬP HÔM NAY", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(when { count == null -> "Ôn tập từ đã lưu"; count > 0 -> "$count từ đến hạn"; else -> "Chưa có từ đến hạn" }, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(when { count == null -> "Kiểm tra những từ cần ôn hôm nay."; count > 0 -> "Ôn lại những từ này để ghi nhớ lâu hơn."; else -> "Bạn có thể học lại các từ đã lưu bất cứ lúc nào." }, color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                    if (count == null || count > 0) {
                        ActionButton("Ôn tập", enabled = canStudy, onClick = { viewModel.navigate(LearningPage.DUE) })
                        TextButton(onClick = { viewModel.startSaved("CONTINUE") }, enabled = canStudy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("study_saved")) { Text("Học tất cả từ đã lưu", color = Primary) }
                    } else {
                        ActionButton("Học từ đã lưu", modifier = Modifier.testTag("study_saved"), enabled = canStudy, onClick = { viewModel.startSaved("CONTINUE") })
                    }
                }
            }
            if (!empty && uiState.savedLoaded) {
                Spacer(Modifier.height(24.dp))
                SavedSearchInput(query) { query = it }
                Spacer(Modifier.height(22.dp))
                Text("Từ của bạn", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!empty) {
            items(filtered, key = { it.wordId }) { saved -> SavedRow(saved, uiState, viewModel) }
            if (query.isNotBlank() && filtered.isEmpty() && uiState.savedCursor == null && !uiState.busy) item {
                Text("Không tìm thấy từ trong kho của bạn.", Modifier.padding(vertical = 24.dp), color = Muted, fontSize = 14.sp)
            }
            if (uiState.savedCursor != null && query.isBlank()) item { OutlineButton("Xem thêm", onClick = viewModel::moreSaved) }
        }
        if (uiState.busy) item { CenterLoading() }
        uiState.error?.let { item { ErrorText(it, viewModel::refreshSaved) } }
        uiState.audioError?.let { item { Text(it, color = Muted, fontSize = 12.sp) } }
    }
}

@Composable private fun SavedSearchInput(value: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Rule, RoundedCornerShape(17.dp)).background(White, RoundedCornerShape(17.dp)).padding(horizontal = 14.dp).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        FallenIcon(AppIcon.Search, Modifier.size(22.dp), tint = Primary)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Tìm trong từ đã lưu", color = Muted, fontSize = 14.sp)
            BasicTextField(value, onChange, Modifier.fillMaxWidth().testTag("saved_search"), singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = Ink, fontSize = 16.sp), cursorBrush = SolidColor(Primary))
        }
        if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { FallenIcon(AppIcon.Close, Modifier.size(20.dp), "Xóa tìm kiếm", tint = Primary) }
    }
}

@Composable private fun SavedRow(saved: SavedWord, uiState: LearningUiState, viewModel: LearningViewModel) {
    val word = saved.word
    val spelling = word?.spelling ?: "Từ không còn khả dụng"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).testTag("saved_${saved.wordId}").clickable(enabled = saved.available && word != null, role = Role.Button) { word?.let { viewModel.openWord(it, LearningPage.SAVED) } }.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(spelling, color = Ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
            val phonetic = word?.phonetic.orEmpty().takeIf { it.any(Char::isLetter) }
            val part = word?.meanings.orEmpty().flatMap { it.partOfSpeech.split('/') }.map { partOfSpeechLabel(it.trim()) }.filter { it.any(Char::isLetter) }.distinct().take(2).joinToString(" · ")
            val metadata = listOfNotNull(phonetic, part.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (metadata.isNotEmpty()) Text(metadata, color = Muted, fontSize = 12.sp)
            val meaning = if (saved.available) word?.meanings.orEmpty().map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; ") else "Không thể mở chi tiết từ này"
            if (meaning.isNotBlank()) Text(meaning, color = Ink, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (word != null && saved.available) IconButton(onClick = { viewModel.speak(word, uiState.britishAccent) }) { FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe $spelling", tint = Primary) }
        IconButton(onClick = { viewModel.askRemove(saved) }, modifier = Modifier.testTag("remove_saved_${saved.wordId}")) {
            FallenIcon(AppIcon.Saved, Modifier.size(21.dp), "Bỏ lưu $spelling", tint = Primary)
        }
    }
    HorizontalDivider(color = Rule)
}
