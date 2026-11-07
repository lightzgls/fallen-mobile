package com.fallen.presentation.features.vocabulary

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@Composable internal fun ColumnScope.SavedScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    Header("Kho từ của bạn")
    Column(Modifier.weight(1f).padding(horizontal = 24.dp)) {
        if (uiState.localAvailable) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Tài khoản", Modifier.weight(1f).testTag("saved_cloud_tab"), onClick = { viewModel.selectSpace(false) })
            OutlineButton("Trên thiết bị", Modifier.weight(1f).testTag("saved_local_tab"), onClick = { viewModel.selectSpace(true) })
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(uiState.savedCount?.let { "$it từ đã lưu" } ?: "Kho từ của bạn", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text(if (uiState.localSpace) "Chỉ lưu trên thiết bị này" else "Ôn lại để nhớ lâu hơn", color = Muted, fontSize = 14.sp)
            }
            Text("Tra cứu thêm", Modifier.clickable { viewModel.navigate(LearningPage.SEARCH) }, color = Primary, fontSize = 14.sp)
        }
        ActionButton("Ôn từ đến hạn", onClick = { viewModel.navigate(LearningPage.DUE) })
        Spacer(Modifier.height(12.dp))
        OutlineButton("Học thẻ ghi nhớ từ kho từ", onClick = { viewModel.startSaved("CONTINUE") })
        Spacer(Modifier.height(20.dp))
        Text("Từ đã lưu", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (uiState.saved.isEmpty() && uiState.savedLoaded && uiState.error == null) EmptyState("Kho từ đang trống", "Lưu từ khi tra cứu hoặc học thẻ ghi nhớ.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.saved, key = { it.wordId }) { saved ->
                Row(Modifier.fillMaxWidth().border(1.dp, Rule, Radius).background(White, Radius).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { saved.word?.let { viewModel.openWord(it, LearningPage.SAVED) } }) {
                        Text(saved.word?.spelling ?: "Từ không còn khả dụng", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(if (saved.available) saved.word?.meanings?.firstOrNull()?.text.orEmpty() else "Không thể mở chi tiết từ này", color = Muted, fontSize = 12.sp)
                    }
                    Text("Xóa", Modifier.clickable { viewModel.askRemove(saved) }.padding(8.dp), color = Primary, fontSize = 14.sp)
                }
            }
            if (uiState.savedCursor != null) item { OutlineButton("Xem thêm", onClick = viewModel::moreSaved) }
        }
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it, viewModel::refreshSaved) }
    }
}
