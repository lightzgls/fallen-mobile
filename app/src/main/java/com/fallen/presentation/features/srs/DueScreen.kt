package com.fallen.presentation.features.srs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun ColumnScope.DueScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    DueContent(
        uiState = uiState,
        onBack = viewModel::back,
        onRetry = viewModel::loadDue,
        onOpenWord = { word -> viewModel.openWord(word, LearningPage.DUE) },
        onStartReview = viewModel::startReview,
    )
}

@Composable
internal fun ColumnScope.DueContent(
    uiState: LearningUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenWord: (Word) -> Unit,
    onStartReview: () -> Unit,
) {
    val dueWords = uiState.due?.items.orEmpty()
    Header(
        title = "Ôn từ đến hạn",
        back = onBack,
        trailing = if (dueWords.isNotEmpty()) {
            { StatusPill("${dueWords.size} từ", tone = StatusTone.NEUTRAL) }
        } else null,
    )
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().testTag("due_list"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        uiState.error?.let { err ->
            item { ErrorText(err, onRetry) }
        }
        if (uiState.busy && uiState.due == null) {
            item {
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        }
        if (dueWords.isNotEmpty()) {
            item {
                FallenCard(color = Tint) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(44.dp).background(White, MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center,
                        ) {
                            FallenIcon(AppIcon.Flip, tint = Primary)
                        }
                        StatusPill("Cần ôn hôm nay", tone = StatusTone.INFO)
                    }
                    Text(
                        "${dueWords.size} từ đến hạn",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        "Ôn lại đúng thời điểm giúp ghi nhớ từ lâu hơn.",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item { SectionHeading("Từ trong lượt ôn") }
            itemsIndexed(dueWords, key = { _, due -> due.word.id }) { index, due ->
                WordRow(
                    word = due.word,
                    detail = due.word.meanings.firstOrNull()?.text.orEmpty(),
                    onClick = { onOpenWord(due.word) },
                    showDivider = index < dueWords.lastIndex,
                )
            }
        } else if (uiState.due?.items?.isEmpty() == true && uiState.error == null && !uiState.busy) {
            item {
                EmptyState(
                    title = "Đã ôn hết",
                    subtitle = "Chưa có từ nào đến hạn hôm nay.",
                    icon = AppIcon.Check,
                    actionLabel = "Về kho từ",
                    onAction = onBack,
                )
            }
        }
    }
    if (dueWords.isNotEmpty()) {
        HorizontalDivider(color = Rule)
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            ActionButton(
                label = "Bắt đầu ôn",
                modifier = Modifier.testTag("review_start"),
                enabled = !uiState.busy,
                loading = uiState.busy,
                onClick = onStartReview,
            )
        }
    }
}
