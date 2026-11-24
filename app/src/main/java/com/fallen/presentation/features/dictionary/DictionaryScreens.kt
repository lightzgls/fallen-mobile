package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*

@Composable internal fun SearchInput(value: String, onValueChange: (String) -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).border(if (focused) 2.dp else 1.dp, if (focused) Primary else Rule, shape)
        .background(White, shape).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Asset("da93a.svg", Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Nhập từ cần tra", color = Muted, fontSize = 14.sp)
            BasicTextField(value, onValueChange, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("search_input"),
                singleLine = true, textStyle = LocalTextStyle.current.copy(color = Ink, fontSize = 16.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus() }))
        }
        if (value.isNotEmpty()) IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(48.dp)) { Asset("86ca5.svg", Modifier.size(20.dp), "Xóa nội dung tìm kiếm") }
    }
}

@Composable internal fun ColumnScope.SearchScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    Text("Tra cứu", Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp),
        color = Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
        SearchInput(uiState.query, viewModel::setQuery)
        Spacer(Modifier.height(20.dp))
        val history = uiState.query.isBlank()
        val count = uiState.localSearchItems.size + uiState.searchItems.size
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (history) "Tra gần đây" else "$count kết quả", Modifier.weight(1f),
                color = if (history) Ink else Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (history && uiState.history.isNotEmpty()) TextButton(onClick = viewModel::askClearHistory) {
                Text("Xóa lịch sử", color = Muted, fontSize = 12.sp)
            }
        }
        val mixedDirections = uiState.localSearchItems.map { it.direction }.distinct().size > 1
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (history) {
                if (!uiState.historyLoaded && uiState.error == null) item { CenterLoading() }
                else if (uiState.history.isEmpty() && uiState.error == null) item {
                    EmptyState("Chưa có từ đã tra", "Những từ bạn tra sẽ xuất hiện ở đây.")
                }
                items(uiState.history, key = { "history_${it.id}" }) { word ->
                    SearchWordRow(word, viewModel) { viewModel.openWord(word, LearningPage.SEARCH) }
                }
            } else {
                if (uiState.searching && count == 0) item { CenterLoading() }
                if (!uiState.searching && count == 0 && uiState.error == null) item {
                    EmptyState("Không tìm thấy từ", "Bạn thử kiểm tra lại cách viết nhé.")
                }
                items(uiState.localSearchItems, key = { "local_${it.key}" }) { entry ->
                    val word = entry.formattedWord
                    SearchResultRow(entry.headword, entry.phonetic,
                        searchPartsOfSpeech(word?.meanings.orEmpty()),
                        word?.meanings.orEmpty().map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; ").ifBlank { entry.shortMeaning },
                        Modifier.testTag("local_${entry.key}"),
                        if (mixedDirections) if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) "Anh–Việt" else "Việt–Anh" else null,
                        onClick = { viewModel.openLocalEntry(entry, LearningPage.SEARCH) },
                        onAudio = if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) ({ viewModel.speak(word ?: Word(entry.key, 1, entry.headword), uiState.britishAccent) }) else null)
                }
                items(uiState.searchItems, key = { "word_${it.id}" }) { word ->
                    SearchWordRow(word, viewModel) { viewModel.openWord(word, LearningPage.SEARCH) }
                }
                if (uiState.searchCursor != null) item { OutlineButton(if (uiState.searching) "Đang tải..." else "Xem thêm", onClick = viewModel::moreSearch) }
            }
            uiState.error?.let { item { ErrorText(it) { viewModel.setQuery(uiState.query) } } }
            uiState.audioError?.let { item { Text(it, color = Muted, fontSize = 12.sp) } }
        }
    }
}

private fun searchPartsOfSpeech(meanings: List<Meaning>): String = meanings
    .flatMap { it.partOfSpeech.split('/') }.map { partOfSpeechLabel(it.trim()) }
    .filter { it.any(Char::isLetter) }.distinct().take(3).joinToString(" · ")

@Composable private fun SearchWordRow(word: Word, viewModel: LearningViewModel, onClick: () -> Unit) {
    SearchResultRow(word.spelling, word.phonetic,
        searchPartsOfSpeech(word.meanings),
        word.meanings.map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; "),
        Modifier.testTag("word_${word.id}"), onClick = onClick,
        onAudio = { viewModel.speak(word, viewModel.state.value.britishAccent) })
}

@Composable private fun SearchResultRow(
    headword: String, phonetic: String, partOfSpeech: String, meaning: String,
    modifier: Modifier = Modifier, direction: String? = null,
    onClick: () -> Unit, onAudio: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier.weight(1f).clickable(role = Role.Button, onClick = onClick).padding(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(headword, color = Ink, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
            val metadata = listOfNotNull(phonetic.takeIf { it.any(Char::isLetter) }, partOfSpeech.takeIf { it.isNotBlank() }, direction).joinToString(" · ")
            if (metadata.isNotBlank()) Text(metadata, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            if (meaning.isNotBlank()) Text(meaning, color = Ink, fontSize = 14.sp, lineHeight = 22.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        onAudio?.let { play -> IconButton(onClick = play) { FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe $headword", tint = Primary) } }
    }
    androidx.compose.material3.HorizontalDivider(color = Rule)
}

@Composable internal fun ColumnScope.DetailScreen(uiState: LearningUiState, viewModel: LearningViewModel, onReport: (() -> Unit)? = null) {
    uiState.localEntry?.let { entry ->
        LocalDetailScreen(entry, uiState, viewModel)
        return
    }
    val word = uiState.word ?: return
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = DictionaryFont)) {
        Header("Từ điển", viewModel::back, trailing = onReport?.let { open ->
            { TextButton(open) { Text("Báo lỗi") } }
        })
        if (uiState.wordUnavailable) {
            Column(Modifier.weight(1f).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                EmptyState("Mục từ không còn khả dụng", "Bạn có thể tra cứu lại để tìm bản mới nhất.")
                ActionButton("Tra cứu lại", onClick = { viewModel.navigate(LearningPage.SEARCH); viewModel.setQuery(word.spelling) })
            }
            return@CompositionLocalProvider
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DictionaryEntryHeading(word.spelling, word.id in uiState.savedWordIds, "save_word") { viewModel.saveWord(word) }
            if (word.phonetic.isNotBlank()) Text(word.phonetic, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
            Pronunciation(word, viewModel, uiState.britishAccent)
            uiState.audioError?.let { AudioError(it) }
            DictionaryWordForms(word.forms)
            DictionaryMeanings(word.meanings.map { meaning ->
                DictionarySense(partOfSpeechLabel(meaning.partOfSpeech), meaning.text,
                    meaning.examples.ifEmpty { if (meaning.example.isBlank()) emptyList() else listOf(DictionaryExample(meaning.example, meaning.translation)) }, meaning.englishGlosses)
            })
            DictionaryEnglishMeanings(word.englishMeanings.map { DictionarySense(partOfSpeechLabel(it.partOfSpeech), it.text, it.examples) })
            DictionaryUsageNotes(word.usageNotes, word.references)
            if (word.related.isNotEmpty()) {
                LocalDictionaryRelated(word.related, word.id)
            } else {
                DictionaryRelatedTabs(uiState.relation, viewModel::loadConnections)
                uiState.connections.forEach { connection -> WordRow(connection.word, connection.word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(connection.word, LearningPage.DETAIL) }) }
                if (uiState.connectionsLoading) CenterLoading()
                else if (uiState.connections.isEmpty() && uiState.error == null) Text("Chưa có từ liên quan.", color = Muted, fontSize = 14.sp)
            }
            uiState.error?.let { ErrorText(it) { viewModel.openWord(word, uiState.previousPage) } }
            uiState.notice?.let { Text(it, color = Green, fontSize = 14.sp) }
        }
    }
}


@Composable private fun ColumnScope.LocalDetailScreen(entry: LocalDictionaryEntry, uiState: LearningUiState, viewModel: LearningViewModel) {
    val presentation = remember(entry) { presentLocalEntry(entry) }
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = DictionaryFont)) {
        Header("Từ điển", viewModel::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DictionaryEntryHeading(entry.headword, uiState.word?.id in uiState.savedWordIds, "save_local_word") { viewModel.saveLocalEntry(entry) }
            uiState.notice?.let { Text(it, color = Green, fontSize = 13.sp) }
            uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            if (presentation.phonetic.isNotBlank()) Text(presentation.phonetic, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
            LocalPronunciation(entry, uiState, viewModel)
            DictionaryWordForms(presentation.forms)
            DictionaryMeanings(presentation.senses)
            DictionaryEnglishMeanings(presentation.englishSenses)
            DictionaryUsageNotes(presentation.usageNotes, presentation.references)
            LocalDictionaryRelated(presentation.related, entry.key)
        }
    }
}

@Composable private fun LocalPronunciation(entry: LocalDictionaryEntry, uiState: LearningUiState, viewModel: LearningViewModel) {
    if (entry.direction != DictionaryDirection.ENGLISH_VIETNAMESE) return
    val word = uiState.word ?: remember(entry.key) { Word(entry.key, 1, entry.headword) }
    Pronunciation(word, viewModel, uiState.britishAccent)
    uiState.audioError?.let { AudioError(it) }
}

@Composable private fun AudioError(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
}

@Composable internal fun Pronunciation(word: Word, viewModel: LearningViewModel, british: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.width(104.dp).height(48.dp).clip(Radius).background(Tint).selectableGroup()) {
            listOf(true to "UK", false to "US").forEach { (accent, label) ->
                val selected = british == accent
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(Radius).background(if (selected) Primary else Tint)
                        .selectable(selected, role = Role.RadioButton) { viewModel.selectAccent(accent) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) OnPrimary else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
        PronounceButton("Nghe", "play_pronunciation", Modifier.weight(1f)) { viewModel.speak(word, british) }
        PronounceButton("Chậm", "play_pronunciation_slow", Modifier.weight(1f)) { viewModel.speak(word, british, slow = true) }
    }
}

@Composable private fun PronounceButton(label: String, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(Radius).border(1.dp, Rule, Radius).background(White)
            .clickable(role = Role.Button, onClickLabel = "Nghe phát âm $label", onClick = onClick).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        if (tag == "play_pronunciation") Asset("57071.svg", Modifier.size(18.dp))
        Text(label, color = Primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable internal fun QuickLearningPopup(uiState: LearningUiState, viewModel: LearningViewModel, onClose: () -> Unit, onSignIn: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = Color.Transparent) {
        Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(min = 360.dp, max = 520.dp).clip(RoundedCornerShape(28.dp)).background(Paper).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("fallEN · Tra nhanh", Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) { Asset("86ca5.svg", Modifier.size(24.dp), "Đóng tra cứu nhanh") }
                }
                SearchInput(uiState.query, viewModel::setQuery)
                val localEntry = uiState.localEntry
                val word = uiState.word
                if (uiState.wordUnavailable) EmptyState("Mục từ không còn khả dụng", "Hãy thử tra cứu một từ khác.")
                else if (word != null && localEntry == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(word.spelling, Modifier.weight(1f), color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 30.sp, lineHeight = 38.sp)
                        OutlineButton(if (word.id in uiState.savedWordIds) "Đã lưu" else "Lưu từ", Modifier.width(104.dp).testTag("save_word"), onClick = { viewModel.saveWord(word) })
                    }
                    if (word.phonetic.isNotBlank()) Text(word.phonetic, color = Ink, fontSize = 13.sp)
                    Pronunciation(word, viewModel, uiState.britishAccent)
                    uiState.audioError?.let { AudioError(it) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        word.meanings.forEachIndexed { i, meaning -> Text("${(i + 1).toString().padStart(2, '0')} · ${partOfSpeechLabel(meaning.partOfSpeech)} — ${meaning.text}", color = Ink, fontSize = 14.sp, lineHeight = 21.sp) }
                        uiState.searchItems.filter { it.id != word.id }.forEach { other -> WordRow(other, other.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(other) }) }
                    }
                } else if (localEntry != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(localEntry.headword, Modifier.weight(1f), color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 30.sp, lineHeight = 38.sp)
                        OutlineButton(if (word?.id in uiState.savedWordIds) "Đã lưu" else "Lưu từ", Modifier.width(104.dp).testTag("save_local_word"), onClick = { viewModel.saveLocalEntry(localEntry) })
                    }
                    if (localEntry.phonetic.isNotBlank()) Text(localEntry.phonetic, color = Muted, fontSize = 13.sp)
                    LocalPronunciation(localEntry, uiState, viewModel)
                    val senses = remember(localEntry) { presentLocalEntry(localEntry).senses }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        senses.forEachIndexed { i, sense ->
                            val label = sense.label.takeIf(String::isNotBlank)?.let { "$it — " }.orEmpty()
                            Text("${(i + 1).toString().padStart(2, '0')} · $label${sense.text}", color = Ink, fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                } else if (uiState.error != null) ErrorText(uiState.error) { viewModel.setQuery(uiState.query) }
                else if (uiState.searching || uiState.searchItems.isNotEmpty()) CenterLoading()
                else if (uiState.query.isBlank()) EmptyState("Tra nhanh", "Nhập từ để xem nghĩa và phát âm.")
                else EmptyState("Không tìm thấy từ", "Thử nhập cách viết khác.")
                uiState.notice?.let { Text(it, color = Green, fontSize = 13.sp) }
            }
        }
    }
}
