package com.fallen.presentation.features.vocabulary

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.*
import com.fallen.R

@Composable internal fun ColumnScope.SavedScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val canStudy = !uiState.busy && (uiState.savedCount?.let { it > 0 } ?: uiState.saved.any { it.available })
    val isEmpty = uiState.savedLoaded && uiState.saved.isEmpty() && uiState.error == null &&
        (uiState.savedCount ?: 0) == 0
    Header("Đã lưu", trailing = {
        if (!isEmpty) {
            TextButton(onClick = { viewModel.startSaved("CONTINUE") }, enabled = canStudy, modifier = Modifier.testTag("study_saved")) {
                Text("Học tất cả", color = if (canStudy) Primary else Muted)
            }
        }
    })
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            item {
                if (isEmpty) {
                    SavedEmptyState { viewModel.navigate(LearningPage.SEARCH) }
                } else if (uiState.saved.isNotEmpty()) {
                    FallenCard(color = SuccessSurface) {
                        Text(uiState.savedCount?.let { "$it từ đã lưu" } ?: "Ôn tập từ đã lưu",
                            color = Green, style = MaterialTheme.typography.titleLarge)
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

@Composable
private fun SavedEmptyState(onSearch: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val cardShape = MaterialTheme.shapes.medium
    FallenCard(color = colors.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(96.dp, 72.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.offset(x = 8.dp, y = (-4).dp).size(64.dp, 48.dp).rotate(14f)
                    .background(colors.secondaryContainer, cardShape))
                Box(
                    Modifier.offset(x = (-6).dp, y = 4.dp).size(64.dp, 48.dp).rotate(-10f)
                        .background(colors.primaryContainer, cardShape),
                    contentAlignment = Alignment.Center,
                ) {
                    FallenIcon(AppIcon.Bookmark, Modifier.size(24.dp), tint = colors.primary)
                }
            }
            Text("Lưu từ đầu tiên", Modifier.semantics { heading() }, color = Ink,
                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text("Lưu từ khi tra cứu để học lại tại đây.", color = Muted,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        ActionButton("Tra cứu từ", onClick = onSearch)
    }
}
