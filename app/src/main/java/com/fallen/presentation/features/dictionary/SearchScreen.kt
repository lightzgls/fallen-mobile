package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*

@Composable
internal fun ColumnScope.SearchScreen(uiState: DictionaryUiState, viewModel: DictionaryViewModel, onOpenWord: (Word) -> Unit) {
    SearchContent(
        uiState = uiState,
        onQueryChange = viewModel::setQuery,
        onClearHistory = viewModel::askClearHistory,
        onOpenWord = onOpenWord,
        onSpeak = { word, british -> viewModel.speak(word, british) },
        onRetry = {
            if (uiState.query.isBlank()) viewModel.refreshHistory()
            else viewModel.setQuery(uiState.query)
        },
    )
}

@Composable
internal fun ColumnScope.SearchContent(
    uiState: DictionaryUiState,
    onQueryChange: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenWord: (Word) -> Unit,
    onSpeak: (Word, Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    Header("Tra cứu")
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
        FallenSearchField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = "Tra từ Anh hoặc Việt",
            inputTag = "search_input",
            clearTag = "search_clear",
            loading = uiState.searching && uiState.query.isNotBlank(),
            autoCorrect = false,
        )
        Spacer(Modifier.height(12.dp))
        if (uiState.query.isBlank()) {
            SectionHeading(
                title = "Tra gần đây",
                action = if (uiState.history.isNotEmpty()) "Xóa lịch sử" else null,
                onAction = if (uiState.history.isNotEmpty()) onClearHistory else null,
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                uiState.error?.let { err ->
                    item {
                        Box(Modifier.padding(bottom = 12.dp)) {
                            ErrorText(err, onRetry)
                        }
                    }
                }
                uiState.audioError?.let { err ->
                    item {
                        Box(Modifier.padding(bottom = 12.dp)) {
                            StatusBanner(
                                message = err,
                                tone = StatusTone.WARNING,
                                modifier = Modifier.testTag("search_audio_error"),
                            )
                        }
                    }
                }
                if (!uiState.historyLoaded && uiState.error == null) {
                    item { LearningListLoading("Đang tải lịch sử tra cứu") }
                } else if (uiState.history.isEmpty() && uiState.error == null) {
                    item {
                        EmptyState(
                            title = "Chưa có từ đã tra",
                            icon = AppIcon.Search,
                        )
                    }
                }
                itemsIndexed(uiState.history, key = { _, word -> "history_${word.id}" }) { index, word ->
                    SearchWordRow(
                        word = word,
                        britishAccent = uiState.britishAccent,
                        onClick = { onOpenWord(word) },
                        onSpeak = onSpeak,
                        showDivider = index < uiState.history.lastIndex,
                    )
                }
            }
        } else {
            DictionarySearchResultsContent(
                uiState = uiState,
                onOpenWord = onOpenWord,
                onSpeak = { word -> onSpeak(word, uiState.britishAccent) },
                onRetry = onRetry,
                onClearQuery = { onQueryChange("") },
            )
        }
    }
}

@Composable
private fun SearchWordRow(
    word: Word,
    britishAccent: Boolean,
    onClick: () -> Unit,
    onSpeak: (Word, Boolean) -> Unit,
    showDivider: Boolean = true,
) {
    SearchResultRow(
        headword = word.spelling,
        phonetic = word.phonetic,
        partOfSpeech = searchPartsOfSpeech(word.meanings),
        meaning = word.meanings.map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; "),
        modifier = Modifier.testTag("word_${word.id}"),
        onClick = onClick,
        onAudio = { onSpeak(word, britishAccent) },
        audioTag = "audio_word_${word.id}",
        showDivider = showDivider,
    )
}
