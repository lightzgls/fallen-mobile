package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import java.text.Normalizer
import java.util.Locale

private data class SearchResult(
    val tag: String,
    val spelling: String,
    val phonetic: String,
    val partOfSpeech: String,
    val meaning: String,
    val direction: DictionaryDirection?,
    val onOpen: () -> Unit,
    val onAudio: (() -> Unit)?,
)

internal fun searchPartsOfSpeech(meanings: List<Meaning>): String = meanings
    .flatMap { it.partOfSpeech.split('/') }
    .map { partOfSpeechLabel(it.trim()) }
    .filter { it.any(Char::isLetter) }
    .distinct()
    .take(3)
    .joinToString(" · ")

@Composable
internal fun ColumnScope.DictionarySearchResultsContent(
    uiState: LearningUiState,
    onOpenLocal: (LocalDictionaryEntry) -> Unit,
    onOpenWord: (Word) -> Unit,
    onSpeak: (Word) -> Unit,
    onMoreSearch: () -> Unit,
    onRetry: () -> Unit,
    onClearQuery: () -> Unit,
) {
    val mixedDirections = remember(uiState.localSearchItems) {
        uiState.localSearchItems.map { it.direction }.distinct().size > 1
    }
    val (exact, others) = remember(
        uiState.query,
        uiState.localSearchItems,
        uiState.searchItems,
        onOpenLocal,
        onOpenWord,
        onSpeak,
    ) {
        val query = exactSpelling(uiState.query)
        val local = uiState.localSearchItems.map { entry ->
            val word = entry.formattedWord
            val meaningText = word?.meanings.orEmpty()
                .map { it.text }
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)
                .joinToString("; ")
                .ifBlank { entry.shortMeaning }
            SearchResult(
                tag = "local_${entry.key}",
                spelling = entry.headword,
                phonetic = entry.phonetic,
                partOfSpeech = searchPartsOfSpeech(word?.meanings.orEmpty()),
                meaning = meaningText,
                direction = entry.direction,
                onOpen = { onOpenLocal(entry) },
                onAudio = if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) {
                    { onSpeak(word ?: Word(entry.key, 1, entry.headword)) }
                } else null,
            )
        }
        val words = uiState.searchItems.map { word ->
            val meaningText = word.meanings
                .map { it.text }
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)
                .joinToString("; ")
            SearchResult(
                tag = "word_${word.id}",
                spelling = word.spelling,
                phonetic = word.phonetic,
                partOfSpeech = searchPartsOfSpeech(word.meanings),
                meaning = meaningText,
                direction = null,
                onOpen = { onOpenWord(word) },
                onAudio = { onSpeak(word) },
            )
        }
        (local + words).partition { exactSpelling(it.spelling) == query }
    }
    val totalCount = exact.size + others.size

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().testTag("search_results_list"),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (uiState.searching && totalCount > 0) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).height(3.dp).clip(CircleShape),
                    color = Primary,
                    trackColor = Rule,
                )
            }
        }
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
        if (totalCount == 0) {
            if (uiState.searching) {
                item { CenterLoading() }
            } else if (uiState.error == null) {
                item {
                    EmptyState(
                        title = "Không tìm thấy từ",
                        subtitle = "Bạn thử kiểm tra lại cách viết hoặc nhập từ khóa khác.",
                        icon = AppIcon.Search,
                        actionLabel = "Xóa từ khóa",
                        onAction = onClearQuery,
                    )
                }
            }
        } else {
            if (exact.isNotEmpty()) {
                item { SearchResultHeading("Khớp chính xác") }
                items(exact, key = SearchResult::tag) { result ->
                    ExactSearchCard(result)
                }
            }
            if (others.isNotEmpty()) {
                item {
                    SearchResultHeading(
                        label = if (exact.isEmpty()) "${others.size} mục từ" else "Kết quả khác",
                        modifier = Modifier.padding(top = if (exact.isEmpty()) 0.dp else 8.dp),
                    )
                }
                itemsIndexed(others, key = { _, result -> result.tag }) { index, result ->
                    SearchResultRow(
                        headword = result.spelling,
                        phonetic = result.phonetic.substringBefore('#').trim(),
                        partOfSpeech = result.partOfSpeech,
                        meaning = result.meaning,
                        modifier = Modifier.testTag(result.tag),
                        direction = if (mixedDirections) result.direction?.directionLabel() else null,
                        onClick = result.onOpen,
                        onAudio = result.onAudio,
                        audioTag = "audio_${result.tag}",
                        showDivider = index < others.lastIndex,
                    )
                }
            }
            if (uiState.searchCursor != null) {
                item {
                    OutlineButton(
                        label = if (uiState.searching) "Đang tải..." else "Xem thêm",
                        modifier = Modifier.padding(top = 12.dp),
                        enabled = !uiState.searching,
                        loading = uiState.searching,
                        onClick = onMoreSearch,
                    )
                }
            }
        }
    }
}

internal fun DictionaryDirection.directionLabel(): String =
    if (this == DictionaryDirection.ENGLISH_VIETNAMESE) "Anh–Việt" else "Việt–Anh"

@Composable
private fun SearchResultHeading(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        modifier.padding(bottom = 8.dp).semantics { heading() },
        color = Muted,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun ExactSearchCard(result: SearchResult) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val preview = remember(result.spelling, result.meaning) { wordPreview(result.spelling, result.meaning) }
    val phonetic = result.phonetic.substringBefore('#').trim()
    // Keep outer Surface non-clickable so inline audio button and card click target never nest.
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = Radius,
        color = colors.primaryContainer,
        border = BorderStroke(1.dp, Primary.copy(alpha = 0.25f)),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .testTag(result.tag)
                    .clickable(role = Role.Button, onClickLabel = "Xem chi tiết ${result.spelling}", onClick = result.onOpen)
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = if (result.onAudio != null) 4.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                result.direction?.let {
                    StatusPill(it.directionLabel(), tone = StatusTone.INFO)
                }
                Text(
                    result.spelling,
                    color = colors.onPrimaryContainer,
                    style = typography.headlineMedium,
                    fontFamily = if (result.direction == DictionaryDirection.VIETNAMESE_ENGLISH) DictionaryFont else FontFamily.Serif,
                )
                if (phonetic.any(Char::isLetter)) {
                    Text(phonetic, color = colors.onSurfaceVariant, style = typography.bodyMedium)
                }
                if (result.partOfSpeech.isNotBlank()) {
                    Text(result.partOfSpeech, color = Primary, style = typography.labelMedium)
                }
                if (preview.isNotBlank()) {
                    Text(
                        preview,
                        color = colors.onPrimaryContainer,
                        style = typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (result.onAudio != null) {
                IconButton(
                    onClick = result.onAudio,
                    modifier = Modifier.padding(end = 8.dp).size(48.dp).testTag("audio_${result.tag}"),
                ) {
                    FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe ${result.spelling}", tint = Primary)
                }
            } else {
                Box(Modifier.padding(end = 16.dp), contentAlignment = Alignment.Center) {
                    FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
                }
            }
        }
    }
}

@Composable
internal fun SearchResultRow(
    headword: String,
    phonetic: String,
    partOfSpeech: String,
    meaning: String,
    modifier: Modifier = Modifier,
    direction: String? = null,
    onClick: () -> Unit,
    onAudio: (() -> Unit)? = null,
    audioTag: String? = null,
    showDivider: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClickLabel = "Xem chi tiết $headword", onClick = onClick)
                    .padding(top = 16.dp, bottom = 16.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    headword,
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val metadata = listOfNotNull(
                    phonetic.takeIf { it.any(Char::isLetter) },
                    partOfSpeech.takeIf { it.isNotBlank() },
                    direction,
                ).joinToString(" · ")
                if (metadata.isNotBlank()) {
                    Text(metadata, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                if (meaning.isNotBlank()) {
                    Text(
                        meaning,
                        color = Ink,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            onAudio?.let { play ->
                IconButton(
                    onClick = play,
                    modifier = Modifier.size(48.dp).background(Tint, MaterialTheme.shapes.medium).then(if (audioTag != null) Modifier.testTag(audioTag) else Modifier),
                ) {
                    FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe $headword", tint = Primary)
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(color = Rule)
        }
    }
}

private fun exactSpelling(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
