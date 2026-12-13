package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*

@Composable
internal fun ColumnScope.SearchScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    SearchContent(
        uiState = uiState,
        onQueryChange = viewModel::setQuery,
        onClearHistory = viewModel::askClearHistory,
        onOpenLocal = { entry -> viewModel.openLocalEntry(entry, LearningPage.SEARCH) },
        onOpenWord = { word -> viewModel.openWord(word, LearningPage.SEARCH) },
        onSpeak = { word, british -> viewModel.speak(word, british) },
        onMoreSearch = viewModel::moreSearch,
        onRetry = {
            if (uiState.query.isBlank()) viewModel.refreshHistory()
            else viewModel.setQuery(uiState.query)
        },
    )
}

@Composable
internal fun ColumnScope.SearchContent(
    uiState: LearningUiState,
    onQueryChange: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenLocal: (LocalDictionaryEntry) -> Unit,
    onOpenWord: (Word) -> Unit,
    onSpeak: (Word, Boolean) -> Unit,
    onMoreSearch: () -> Unit,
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
                    item { CenterLoading() }
                } else if (uiState.history.isEmpty() && uiState.error == null) {
                    item {
                        EmptyState(
                            title = "Chưa có từ đã tra",
                            subtitle = "Gõ từ tiếng Anh hoặc tiếng Việt vào ô phía trên để xem nghĩa, ví dụ và phát âm.",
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
                onOpenLocal = onOpenLocal,
                onOpenWord = onOpenWord,
                onSpeak = { word -> onSpeak(word, uiState.britishAccent) },
                onMoreSearch = onMoreSearch,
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

@Composable
internal fun ColumnScope.DetailScreen(
    uiState: LearningUiState,
    viewModel: LearningViewModel,
    onReport: (() -> Unit)? = null,
) {
    val lookupTerm: (String) -> Unit = { term ->
        viewModel.navigate(LearningPage.SEARCH)
        viewModel.setQuery(term)
    }
    uiState.localEntry?.let { entry ->
        LocalDetailContent(
            entry = entry,
            uiState = uiState,
            onBack = viewModel::back,
            onSaveLocal = viewModel::saveLocalEntry,
            onSpeak = { word, british, slow -> viewModel.speak(word, british, slow) },
            onLookupTerm = lookupTerm,
        )
        return
    }
    DetailContent(
        uiState = uiState,
        onBack = viewModel::back,
        onReport = onReport,
        onSaveWord = { word -> viewModel.saveWord(word) },
        onSpeak = { word, british, slow -> viewModel.speak(word, british, slow) },
        onSelectRelation = viewModel::loadConnections,
        onOpenConnection = { word -> viewModel.openWord(word, LearningPage.DETAIL) },
        onRetryWord = { word -> viewModel.openWord(word, uiState.previousPage) },
        onLookupTerm = lookupTerm,
    )
}

@Composable
internal fun ColumnScope.DetailContent(
    uiState: LearningUiState,
    onBack: () -> Unit,
    onReport: (() -> Unit)? = null,
    onSaveWord: (Word) -> Unit,
    onSpeak: (Word, Boolean, Boolean) -> Unit,
    onSelectRelation: (ConnectionType) -> Unit,
    onOpenConnection: (Word) -> Unit,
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
                { TextButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) { Text("Báo lỗi") } }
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
                .verticalScroll(rememberScrollState())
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
            if (word.related.isNotEmpty()) {
                LocalDictionaryRelated(word.related, word.id, onLookupTerm = onLookupTerm)
            } else {
                DictionaryRelatedTabs(uiState.relation, onSelect = onSelectRelation)
                if (uiState.connectionsLoading) {
                    CenterLoading()
                } else if (uiState.connections.isNotEmpty()) {
                    FallenCard {
                        uiState.connections.forEachIndexed { index, connection ->
                            WordRow(
                                word = connection.word,
                                detail = connection.word.meanings.firstOrNull()?.text.orEmpty(),
                                onClick = { onOpenConnection(connection.word) },
                                showDivider = index < uiState.connections.lastIndex,
                            )
                        }
                    }
                } else if (uiState.error == null) {
                    Text("Chưa có từ liên quan.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.LocalDetailContent(
    entry: LocalDictionaryEntry,
    uiState: LearningUiState,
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
                .verticalScroll(rememberScrollState())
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
private fun AudioError(message: String) {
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
                "Nghe chậm",
                color = if (slow) OnPrimary else Muted,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun QuickLearningPopup(
    uiState: LearningUiState,
    viewModel: LearningViewModel,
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
    uiState: LearningUiState,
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
                            "fallEN · Tra nhanh",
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
                                        if (uiState.quickMatchedForm) {
                                            Text(
                                                "Dạng gốc của “${uiState.query.trim()}”",
                                                color = Muted,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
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
                                        FallenIcon(
                                            if (saved) AppIcon.Saved else AppIcon.Bookmark,
                                            Modifier.size(21.dp),
                                            if (saved) "Đã lưu" else "Lưu từ",
                                            tint = Primary,
                                        )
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
                                    Text("Cuộn để xem thêm", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        uiState.error != null -> ErrorText(uiState.error) { onQueryChange(uiState.query) }
                        uiState.searching || uiState.searchItems.isNotEmpty() -> CenterLoading()
                        uiState.query.isBlank() -> EmptyState(
                            title = "Tra nhanh",
                            subtitle = "Nhập từ để xem nghĩa và phát âm.",
                            icon = AppIcon.Search,
                        )
                        else -> EmptyState(
                            title = "Không tìm thấy từ",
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
            Text("0.75×", color = if (slow) OnPrimary else Muted, style = MaterialTheme.typography.labelLarge)
        }
    }
}
