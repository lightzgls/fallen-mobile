package com.fallen.presentation.features.study

import androidx.compose.ui.res.stringResource
import com.fallen.R
import com.fallen.presentation.features.vocabulary.VocabularyUiState
import com.fallen.presentation.features.vocabulary.VocabularyViewModel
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
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White

@Composable
internal fun ColumnScope.DueScreen(
    uiState: VocabularyUiState,
    viewModel: VocabularyViewModel,
    onBack: () -> Unit,
    onOpenWord: (Word) -> Unit,
    onStartReview: () -> Unit,
) {
    DueContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = { viewModel.loadDue() },
        onOpenWord = onOpenWord,
        onStartReview = onStartReview,
    )
}

@Composable
internal fun ColumnScope.DueContent(
    uiState: VocabularyUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenWord: (Word) -> Unit,
    onStartReview: () -> Unit,
) {
    val dueWords = uiState.due?.items.orEmpty()
    Header("Ôn từ đến hạn", onBack)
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
                LearningListLoading("Đang tải từ đến hạn")
            }
        }
        if (dueWords.isNotEmpty()) {
            item {
                FallenCard(color = Tint) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            Modifier.size(52.dp).background(White, MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center,
                        ) {
                            FallenIcon(AppIcon.Flip, tint = Primary)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.can_on_hom_nay), color = Primary, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${dueWords.size} từ đến hạn",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        }
                    }
                }
            }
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
