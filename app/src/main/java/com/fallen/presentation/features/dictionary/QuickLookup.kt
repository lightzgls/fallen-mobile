package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.OnPrimary
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Radius
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

@Composable
internal fun QuickLearningPopup(
    uiState: DictionaryUiState,
    viewModel: DictionaryViewModel,
    onClose: () -> Unit,
) {
    QuickLearningContent(
        uiState = uiState,
        onClose = onClose,
        onQueryChange = viewModel::setQuery,
        onSaveLocal = viewModel::saveLocalEntry,
        onSaveWord = { word -> viewModel.saveWord(word) },
        onOpenWord = { word -> viewModel.openWord(word) },
        onSpeak = { word, british, slow -> viewModel.speak(word, british, slow) },
    )
}

@Composable
internal fun QuickLearningContent(
    uiState: DictionaryUiState,
    onClose: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSaveLocal: (LocalDictionaryEntry) -> Unit,
    onSaveWord: (Word) -> Unit,
    onOpenWord: (Word) -> Unit,
    onSpeak: (Word, Boolean, Boolean) -> Unit,
) {
    Surface(Modifier.fillMaxWidth(), color = Color.Transparent) {
        Box(
            Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 540.dp),
                shape = Radius,
                color = Paper,
                border = BorderStroke(1.dp, Rule),
                shadowElevation = 6.dp,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Rule),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.fallen_tra_nhanh),
                            Modifier.weight(1f),
                            color = Ink,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                            FallenIcon(AppIcon.Close, Modifier.size(21.dp), "Đóng tra cứu nhanh", tint = Primary)
                        }
                    }
                    FallenSearchField(
                        value = uiState.query,
                        onValueChange = onQueryChange,
                        placeholder = "Nhập từ cần tra",
                        inputTag = "search_input",
                        clearTag = "search_clear",
                        loading = uiState.searching && uiState.query.isNotBlank(),
                        autoCorrect = false,
                    )
                    val entry = uiState.localEntry
                    val word = uiState.word
                    when {
                        uiState.wordUnavailable -> EmptyState(
                            title = "Mục từ không còn khả dụng",
                            subtitle = "Hãy thử tra cứu một từ khác.",
                            icon = AppIcon.Search,
                        )
                        entry != null || word != null -> {
                            val title = entry?.headword ?: word!!.spelling
                            val phonetic = entry?.phonetic ?: word?.phonetic.orEmpty()
                            val senses = if (entry != null) remember(entry) { presentLocalEntry(entry).senses } else word!!.meanings.map { meaning ->
                                DictionarySense(
                                    partOfSpeechLabel(meaning.partOfSpeech),
                                    meaning.text,
                                    meaning.examples.ifEmpty {
                                        if (meaning.example.isBlank()) emptyList()
                                        else listOf(DictionaryExample(meaning.example, meaning.translation))
                                    },
                                    meaning.englishGlosses,
                                )
                            }
                            val saved = word != null && word.id in uiState.savedWordIds
                            val scroll = rememberScrollState()
                            Column(
                                Modifier.weight(1f).verticalScroll(scroll).padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            title,
                                            color = Ink,
                                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (entry != null) onSaveLocal(entry) else if (word != null) onSaveWord(word) },
                                        enabled = !saved && !uiState.busy,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(if (saved) Tint else White, MaterialTheme.shapes.small)
                                            .border(1.dp, if (saved) Primary.copy(alpha = 0.35f) else Rule, MaterialTheme.shapes.small)
                                            .testTag(if (entry != null) "save_local_word" else "save_word"),
                                    ) {
                                        SaveMark(saved, if (saved) "Đã lưu" else "Lưu từ")
                                    }
                                }
                                if (phonetic.any(Char::isLetter)) {
                                    Text(phonetic, color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                if (entry == null || entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) {
                                    val speechWord = word ?: remember(entry?.key) { Word(entry?.key.orEmpty(), 1, title) }
                                    QuickPronunciation(speechWord, onSpeak)
                                }
                                uiState.audioError?.let { AudioError(it) }
                                uiState.error?.let { ErrorText(it) { onQueryChange(uiState.query) } }
                                HorizontalDivider(color = Rule)
                                senses.forEachIndexed { index, sense ->
                                    val newPos = sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)
                                    if (newPos) {
                                        StatusPill(sense.label, tone = StatusTone.INFO)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (senses.size > 1) {
                                            Text("${index + 1}.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(sense.text, color = Ink, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                            sense.englishGlosses.forEach {
                                                Text(it, color = Muted, style = MaterialTheme.typography.bodySmall)
                                            }
                                            sense.examples.forEach { example ->
                                                ExamplePassage(example.text, example.translation)
                                            }
                                        }
                                    }
                                }
                                if (entry == null) {
                                    val otherWords = uiState.searchItems.filter { it.id != word?.id }
                                    otherWords.forEachIndexed { index, other ->
                                        WordRow(
                                            word = other,
                                            detail = other.meanings.firstOrNull()?.text.orEmpty(),
                                            onClick = { onOpenWord(other) },
                                            showDivider = index < otherWords.lastIndex,
                                        )
                                    }
                                }
                            }
                            if (scroll.canScrollForward) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FallenIcon(AppIcon.Down, Modifier.size(14.dp), tint = Muted)
                                    Text(stringResource(R.string.cuon_de_xem_them), color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        uiState.error != null -> ErrorText(uiState.error) { onQueryChange(uiState.query) }
                        uiState.suggested && uiState.searchItems.isNotEmpty() -> Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("quick_suggestions"),
                        ) {
                            Text(stringResource(R.string.co_phai_ban_muon_tim), color = Muted, style = MaterialTheme.typography.labelLarge)
                            uiState.searchItems.forEachIndexed { index, close ->
                                WordRow(
                                    word = close,
                                    detail = close.meanings.firstOrNull()?.text.orEmpty(),
                                    onClick = { onOpenWord(close) },
                                    showDivider = index < uiState.searchItems.lastIndex,
                                )
                            }
                        }
                        uiState.searching || uiState.searchItems.isNotEmpty() -> CenterLoading()
                        uiState.query.isBlank() -> EmptyState(
                            title = "Tra nhanh",
                            icon = AppIcon.Search,
                        )
                        else -> EmptyState(
                            title = "Không tìm thấy từ này",
                            subtitle = "Thử nhập cách viết khác.",
                            icon = AppIcon.Search,
                        )
                    }
                    uiState.notice?.let {
                        StatusBanner(it, tone = StatusTone.SUCCESS, modifier = Modifier.testTag("quick_notice"))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPronunciation(word: Word, onSpeak: (Word, Boolean, Boolean) -> Unit) {
    var slow by rememberSaveable(word.id) { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(true to "UK", false to "US").forEach { (accent, label) ->
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(Radius)
                    .background(Tint)
                    .border(1.dp, Primary.copy(alpha = 0.25f), Radius)
                    .clickable(role = Role.Button, onClickLabel = "Nghe giọng $label") {
                        onSpeak(word, accent, slow)
                    }
                    .testTag(if (accent) "quick_audio_uk" else "quick_audio_us")
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FallenIcon(AppIcon.Audio, Modifier.size(18.dp), tint = Primary)
                Text(label, color = Primary, style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .clip(Radius)
                .border(1.dp, if (slow) Primary else Rule, Radius)
                .background(if (slow) Primary else Color.Transparent)
                .selectable(slow, role = Role.Checkbox) { slow = !slow }
                .testTag("quick_slow")
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FallenIcon(
                AppIcon.Speed,
                Modifier.size(18.dp),
                if (slow) "Tắt nghe chậm" else "Bật nghe chậm",
                tint = if (slow) OnPrimary else Muted,
            )
            Text(stringResource(R.string.speed_0_75), color = if (slow) OnPrimary else Muted, style = MaterialTheme.typography.labelLarge)
        }
    }
}
