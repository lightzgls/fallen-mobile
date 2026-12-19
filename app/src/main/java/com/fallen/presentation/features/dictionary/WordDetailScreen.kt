package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.OnPrimary
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Radius
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

@Composable
internal fun ColumnScope.DetailScreen(
    uiState: DictionaryUiState,
    viewModel: DictionaryViewModel,
    onBack: () -> Unit,
    onRetryWord: (Word) -> Unit,
    onLookUp: (String) -> Unit,
    onReport: (() -> Unit)? = null,
) {
    uiState.localEntry?.let { entry ->
        LocalDetailContent(
            entry = entry,
            uiState = uiState,
            onBack = onBack,
            onSaveLocal = viewModel::saveLocalEntry,
            onSpeak = { word, british, slow -> viewModel.speak(word, british, slow) },
            onLookupTerm = onLookUp,
        )
        return
    }
    if (uiState.word == null) {
        // The word is still loading, for example one opened from the home-screen widget.
        Header(title = "Từ điển", back = onBack)
        Column(Modifier.weight(1f).padding(24.dp)) {
            val error = uiState.error
            if (error != null) EmptyState(title = "Chưa mở được mục từ", subtitle = error)
            else LearningListLoading("Đang mở mục từ")
        }
        return
    }
    DetailContent(
        uiState = uiState,
        onBack = onBack,
        onReport = onReport,
        onSaveWord = { word -> viewModel.saveWord(word) },
        onSpeak = { word, british, slow -> viewModel.speak(word, british, slow) },
        onRetryWord = onRetryWord,
        onLookupTerm = onLookUp,
    )
}

@Composable
internal fun ColumnScope.DetailContent(
    uiState: DictionaryUiState,
    onBack: () -> Unit,
    onReport: (() -> Unit)? = null,
    onSaveWord: (Word) -> Unit,
    onSpeak: (Word, Boolean, Boolean) -> Unit,
    onRetryWord: (Word) -> Unit,
    onLookupTerm: (String) -> Unit,
) {
    val word = uiState.word ?: return
    val saved = word.id in uiState.savedWordIds
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = DictionaryFont)) {
        Header(
            title = "Từ điển",
            back = onBack,
            trailing = onReport?.let { open ->
                { TextButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.bao_loi)) } }
            },
        )
        if (uiState.wordUnavailable) {
            Column(Modifier.weight(1f).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                EmptyState(
                    title = "Mục từ không còn khả dụng",
                    subtitle = "Bạn có thể tra cứu lại để tìm bản mới nhất.",
                    icon = AppIcon.Search,
                )
                ActionButton("Tra cứu lại", onClick = { onLookupTerm(word.spelling) })
            }
            return@CompositionLocalProvider
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(key(word.id) { rememberScrollState() }) // A related word opens at its top.
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DictionaryEntryHeading(
                    spelling = word.spelling,
                    saved = saved,
                    tag = "save_word",
                    enabled = !saved && !uiState.busy,
                    onSave = { onSaveWord(word) },
                )
                uiState.notice?.let {
                    StatusBanner(it, tone = StatusTone.SUCCESS, modifier = Modifier.testTag("detail_notice"))
                }
                uiState.error?.let {
                    ErrorText(it) { onRetryWord(word) }
                }
                if (word.phonetic.isNotBlank()) {
                    Text(word.phonetic, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                Pronunciation(word, uiState.britishAccent, onSpeak)
                uiState.audioError?.let { AudioError(it) }
            }
            DictionaryMeanings(word.meanings.map { meaning ->
                DictionarySense(
                    partOfSpeechLabel(meaning.partOfSpeech),
                    meaning.text,
                    meaning.examples.ifEmpty {
                        if (meaning.example.isBlank()) emptyList()
                        else listOf(DictionaryExample(meaning.example, meaning.translation))
                    },
                    meaning.englishGlosses,
                )
            }, headword = word.spelling)
            DictionaryWordForms(word.forms)
            DictionaryEnglishMeanings(word.englishMeanings.map {
                DictionarySense(partOfSpeechLabel(it.partOfSpeech), it.text, it.examples)
            })
            DictionaryUsageNotes(word.usageNotes, word.references, onLookupTerm = onLookupTerm)
            LocalDictionaryRelated(word.related, word.id, onLookupTerm = onLookupTerm)
        }
    }
}

@Composable
internal fun ColumnScope.LocalDetailContent(
    entry: LocalDictionaryEntry,
    uiState: DictionaryUiState,
    onBack: () -> Unit,
    onSaveLocal: (LocalDictionaryEntry) -> Unit,
    onSpeak: (Word, Boolean, Boolean) -> Unit,
    onLookupTerm: (String) -> Unit,
) {
    val presentation = remember(entry) { presentLocalEntry(entry) }
    val saved = uiState.word?.id in uiState.savedWordIds
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = DictionaryFont)) {
        Header("Từ điển", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(key(entry.key) { rememberScrollState() })
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DictionaryEntryHeading(
                    spelling = entry.headword,
                    saved = saved,
                    tag = "save_local_word",
                    enabled = !saved && !uiState.busy,
                    onSave = { onSaveLocal(entry) },
                )
                StatusPill(entry.direction.directionLabel(), tone = StatusTone.INFO)
                uiState.notice?.let {
                    StatusBanner(it, tone = StatusTone.SUCCESS, modifier = Modifier.testTag("detail_notice"))
                }
                uiState.error?.let { ErrorText(it) }
                if (presentation.phonetic.isNotBlank()) {
                    Text(presentation.phonetic, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) {
                    val word = uiState.word ?: remember(entry.key) { Word(entry.key, 1, entry.headword) }
                    Pronunciation(word, uiState.britishAccent, onSpeak)
                    uiState.audioError?.let { AudioError(it) }
                }
            }
            DictionaryMeanings(presentation.senses, headword = entry.headword)
            DictionaryWordForms(presentation.forms)
            DictionaryEnglishMeanings(presentation.englishSenses)
            DictionaryUsageNotes(presentation.usageNotes, presentation.references, onLookupTerm = onLookupTerm)
            LocalDictionaryRelated(presentation.related, entry.key, onLookupTerm = onLookupTerm)
        }
    }
}

@Composable
internal fun AudioError(message: String) {
    StatusBanner(message = message, tone = StatusTone.WARNING, modifier = Modifier.testTag("detail_audio_error"))
}

@Composable
internal fun Pronunciation(
    word: Word,
    british: Boolean,
    onSpeak: (Word, Boolean, Boolean) -> Unit,
) {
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
                    .background(if (accent == british) Tint else White)
                    .border(1.dp, if (accent == british) Primary else Rule, Radius)
                    .clickable(role = Role.Button, onClickLabel = "Nghe giọng $label") {
                        onSpeak(word, accent, slow)
                    }
                    .testTag(if (accent) "play_pronunciation_uk" else "play_pronunciation_us")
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
                .selectable(selected = slow, role = Role.Checkbox) { slow = !slow }
                .testTag("play_pronunciation_slow")
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.nghe_cham),
                color = if (slow) OnPrimary else Muted,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
