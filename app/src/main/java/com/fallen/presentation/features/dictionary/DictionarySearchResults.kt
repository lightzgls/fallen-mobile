package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.port.DictionaryDirection
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel
import java.text.Normalizer
import java.util.Locale

private data class SearchResult(
    val tag: String,
    val spelling: String,
    val phonetic: String,
    val meaning: String,
    val direction: DictionaryDirection?,
    val onOpen: () -> Unit,
)

@Composable
internal fun ColumnScope.DictionarySearchResults(uiState: LearningUiState, viewModel: LearningViewModel) {
    if (uiState.localSearchItems.isEmpty() && uiState.searchItems.isEmpty()) {
        if (uiState.searching) CenterLoading()
        else if (uiState.error == null) EmptyState("Không tìm thấy từ", "Thử một cách viết khác.")
        if (uiState.searchCursor == null) return
    }

    val (exact, others) = remember(uiState.query, uiState.localSearchItems, uiState.searchItems, viewModel) {
        val query = exactSpelling(uiState.query)
        val local = uiState.localSearchItems.map { entry ->
            SearchResult("local_${entry.key}", entry.headword, entry.phonetic, entry.shortMeaning, entry.direction) {
                viewModel.openLocalEntry(entry, LearningPage.SEARCH)
            }
        }
        val words = uiState.searchItems.map { word ->
            SearchResult("word_${word.id}", word.spelling, word.phonetic, word.meanings.firstOrNull()?.text.orEmpty(), null) {
                viewModel.openWord(word, LearningPage.SEARCH)
            }
        }
        (local + words).partition { exactSpelling(it.spelling) == query }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (exact.isNotEmpty()) {
            item { SearchResultHeading("Khớp chính xác") }
            items(exact, key = SearchResult::tag) { ExactSearchCard(it) }
        }
        if (others.isNotEmpty()) {
            item {
                SearchResultHeading(
                    if (exact.isEmpty()) "${others.size} mục từ" else "Kết quả khác",
                    Modifier.padding(top = if (exact.isEmpty()) 0.dp else 8.dp),
                )
            }
            items(others, key = SearchResult::tag) { result ->
                WordListItem(result.spelling, result.meaning, result.onOpen, Modifier.testTag(result.tag))
            }
        }
        if (uiState.searchCursor != null) item {
            OutlineButton(
                if (uiState.searching) "Đang tải..." else "Xem thêm",
                modifier = Modifier.padding(top = 12.dp),
                onClick = viewModel::moreSearch,
            )
        }
    }
}

@Composable
private fun SearchResultHeading(label: String, modifier: Modifier = Modifier) {
    Text(
        label, modifier.padding(bottom = 8.dp).semantics { heading() },
        color = Muted, style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun ExactSearchCard(result: SearchResult) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val preview = remember(result.spelling, result.meaning) { wordPreview(result.spelling, result.meaning) }
    val phonetic = result.phonetic.substringBefore('#').trim()
    FallenCard(
        modifier = Modifier.padding(bottom = 8.dp).testTag(result.tag),
        color = colors.primaryContainer,
        onClick = result.onOpen,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                result.direction?.let {
                    Text(
                        if (it == DictionaryDirection.ENGLISH_VIETNAMESE) "Anh–Việt" else "Việt–Anh",
                        color = colors.primary, style = typography.labelMedium,
                    )
                }
                Text(
                    result.spelling, color = colors.onPrimaryContainer, style = typography.headlineMedium,
                    fontFamily = if (result.direction == DictionaryDirection.VIETNAMESE_ENGLISH) DictionaryFont else FontFamily.Serif,
                )
                if (phonetic.isNotBlank()) Text(phonetic, color = colors.onSurfaceVariant, style = typography.bodyMedium)
                if (preview.isNotBlank()) Text(
                    preview, color = colors.onPrimaryContainer, style = typography.bodyLarge,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            FallenIcon(AppIcon.Next, tint = colors.primary)
        }
    }
}

private fun exactSpelling(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
