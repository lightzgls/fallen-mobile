package com.fallen.presentation.features.vocabulary

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    Header("Kho từ", trailing = {
        TextButton(onClick = { viewModel.startSaved("CONTINUE") }, enabled = canStudy, modifier = Modifier.testTag("study_saved")) {
            Text("Học tất cả", color = if (canStudy) Primary else Muted)
        }
    })
    Column(Modifier.weight(1f).padding(horizontal = 24.dp)) {
        Text(uiState.savedCount?.let { "$it từ đã lưu" } ?: "Từ đã lưu", Modifier.padding(top = 8.dp, bottom = 16.dp), color = Muted, fontSize = 14.sp)
        ActionButton("Ôn từ đến hạn", enabled = canStudy, onClick = { viewModel.navigate(LearningPage.DUE) })
        Spacer(Modifier.height(20.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (uiState.saved.isEmpty() && uiState.savedLoaded && uiState.error == null) item {
                EmptyState("Kho từ đang trống", "Lưu từ khi tra cứu hoặc học thẻ ghi nhớ.")
            }
            items(uiState.saved, key = { it.wordId }) { saved ->
                val word = saved.word
                val spelling = word?.spelling ?: "Từ không còn khả dụng"
                WordListItem(spelling, if (saved.available) word?.meanings?.firstOrNull()?.text.orEmpty() else "Không thể mở chi tiết từ này",
                    onClick = { word?.let { viewModel.openWord(it, LearningPage.SAVED) } },
                    modifier = Modifier.testTag("saved_${saved.wordId}"), enabled = saved.available && word != null,
                    trailing = {
                        IconButton(onClick = { viewModel.askRemove(saved) }, modifier = Modifier.size(48.dp).testTag("remove_saved_${saved.wordId}")) {
                            Icon(painterResource(R.drawable.ic_delete), "Xóa $spelling khỏi kho", tint = Muted, modifier = Modifier.size(22.dp))
                        }
                    }
                )
            }
            if (uiState.savedCursor != null) item { OutlineButton("Xem thêm", onClick = viewModel::moreSaved) }
        }
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it, viewModel::refreshSaved) }
    }
}
