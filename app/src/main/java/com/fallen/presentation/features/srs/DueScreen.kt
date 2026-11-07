package com.fallen.presentation.features.srs

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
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

@Composable internal fun ColumnScope.DueScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    Header("Ôn từ đến hạn", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (uiState.localAvailable) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Tài khoản", Modifier.clickable { viewModel.selectSpace(false) }.testTag("due_cloud_tab"), color = if (uiState.localSpace) Muted else Primary)
            Text("Trên thiết bị", Modifier.clickable { viewModel.selectSpace(true) }.testTag("due_local_tab"), color = if (uiState.localSpace) Primary else Muted)
        }
        Text(if (uiState.due == null) "Từ đến hạn" else "${uiState.due.items.size} từ đến hạn", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(if (uiState.localSpace) "Lịch ôn chỉ lưu trên thiết bị này." else "Xem lại những từ cần ôn hôm nay.", color = Muted, fontSize = 14.sp)
        uiState.due?.items?.forEach { due -> WordRow(due.word, "Cấp độ ${due.level} · Đến hạn ${due.dueDate}", onClick = { viewModel.openWord(due.word, LearningPage.DUE) }) }
        if (uiState.due?.items?.isEmpty() == true && uiState.error == null) EmptyState("Đã ôn hết", "Chưa có từ nào đến hạn hôm nay.")
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it, viewModel::loadDue) }
    }
    if (!uiState.due?.items.isNullOrEmpty()) Box(Modifier.fillMaxWidth().padding(24.dp)) { ActionButton("Bắt đầu ôn", modifier = Modifier.testTag("review_start"), onClick = viewModel::startReview) }
}
