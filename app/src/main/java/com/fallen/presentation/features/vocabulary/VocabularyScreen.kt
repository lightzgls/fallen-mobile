package com.fallen.presentation.features.vocabulary

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.components.*
import com.fallen.R

@Composable internal fun ColumnScope.SavedScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val canStudy = !uiState.busy && (uiState.savedCount?.let { it > 0 } ?: uiState.saved.any { it.available })
    Header("Đã lưu", trailing = {
        TextButton(onClick = { viewModel.startSaved("CONTINUE") }, enabled = canStudy, modifier = Modifier.testTag("study_saved")) {
            Text("Học tất cả", color = if (canStudy) Primary else Muted)
        }
    })
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            item {
                Text(uiState.savedCount?.let { "$it từ đã lưu" } ?: "Từ đã lưu", Modifier.padding(bottom = 16.dp), color = Muted, fontSize = 14.sp)
                if (uiState.savedLoaded && uiState.saved.isEmpty()) {
                    FallenCard(color = Tint) {
                        FallenIcon(AppIcon.Bookmark, Modifier.size(36.dp), tint = Primary)
                        Text("Bắt đầu kho từ của bạn", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("Lưu từ khi tra cứu để học lại tại đây.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        ActionButton("Tra cứu từ", onClick = { viewModel.navigate(LearningPage.SEARCH) })
                    }
                } else {
                    FallenCard(color = Tint) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FallenIcon(AppIcon.Flip, tint = Primary)
                            Text("Ôn tập từ đã lưu", color = Ink, style = MaterialTheme.typography.titleSmall)
                        }
                        ActionButton("Ôn từ đến hạn", enabled = canStudy, onClick = { viewModel.navigate(LearningPage.DUE) })
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            itemsIndexed(uiState.saved, key = { _, saved -> saved.wordId }) { index, saved ->
                val word = saved.word
                val spelling = word?.spelling ?: "Từ không còn khả dụng"
                WordListItem(spelling, if (saved.available) word?.meanings?.firstOrNull()?.text.orEmpty() else "Không thể mở chi tiết từ này",
                    onClick = { word?.let { viewModel.openWord(it, LearningPage.SAVED) } },
                    modifier = Modifier.testTag("saved_${saved.wordId}").clip(RoundedCornerShape(
                        topStart = if (index == 0) 24.dp else 0.dp, topEnd = if (index == 0) 24.dp else 0.dp,
                        bottomStart = if (index == uiState.saved.lastIndex) 24.dp else 0.dp, bottomEnd = if (index == uiState.saved.lastIndex) 24.dp else 0.dp))
                        .background(White).padding(horizontal = 16.dp), enabled = saved.available && word != null,
                    trailing = {
                        IconButton(onClick = { viewModel.askRemove(saved) }, modifier = Modifier.size(48.dp).testTag("remove_saved_${saved.wordId}")) {
                            Icon(painterResource(R.drawable.ic_delete), "Xóa $spelling khỏi kho", tint = Muted, modifier = Modifier.size(22.dp))
                        }
                    }
                )
            }
            if (uiState.savedCursor != null) item { OutlineButton("Xem thêm", onClick = viewModel::moreSaved) }
        if (uiState.busy) item { CenterLoading() }
        uiState.error?.let { item { ErrorText(it, viewModel::refreshSaved) } }
    }
}
