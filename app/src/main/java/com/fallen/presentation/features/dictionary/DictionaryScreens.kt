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
    val shape = RoundedCornerShape(20.dp)
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).border(if (focused) 2.dp else 1.dp, if (focused) Primary else Rule, shape)
        .background(White, shape).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FallenIcon(AppIcon.Search, Modifier.size(23.dp), tint = if (focused) Primary else Muted)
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
    Header("Từ điển")
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(16.dp))
        SearchInput(uiState.query, viewModel::setQuery)
        Spacer(Modifier.height(20.dp))
        if (uiState.query.isBlank()) {
            SectionHeading("Tra gần đây", "Xóa lịch sử".takeIf { uiState.history.isNotEmpty() }, viewModel::askClearHistory)
            Spacer(Modifier.height(12.dp))
            if (!uiState.historyLoaded && uiState.error == null) CenterLoading()
            else if (uiState.history.isEmpty() && uiState.error == null) EmptyState("Chưa có từ đã tra", "Tìm một từ để bắt đầu.")
            else LazyColumn(Modifier.weight(1f).background(White, Radius).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(uiState.history, key = { it.id }) { word -> WordRow(word, word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(word, LearningPage.SEARCH) }) }
            }
        } else {
            val count = uiState.localSearchItems.size + uiState.searchItems.size
            if (count > 0) {
                Text("$count mục từ", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
            }
            if (uiState.searching && uiState.searchItems.isEmpty() && uiState.localSearchItems.isEmpty()) CenterLoading()
            if (!uiState.searching && uiState.searchItems.isEmpty() && uiState.localSearchItems.isEmpty() && uiState.error == null) EmptyState("Không tìm thấy từ", "Thử một cách viết khác.")
            LazyColumn(Modifier.weight(1f).background(White, Radius).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(uiState.localSearchItems, key = { it.key }) { entry ->
                    LocalEntryRow(entry) { viewModel.openLocalEntry(entry, LearningPage.SEARCH) }
                }
                items(uiState.searchItems, key = { it.id }) { word -> WordRow(word, word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(word, LearningPage.SEARCH) }) }
                if (uiState.searchCursor != null) item { OutlineButton(if (uiState.searching) "Đang tải..." else "Xem thêm", onClick = viewModel::moreSearch) }
            }
        }
        uiState.error?.let { ErrorText(it) { viewModel.setQuery(uiState.query) } }
    }
}

@Composable private fun LocalEntryRow(entry: LocalDictionaryEntry, onClick: () -> Unit) {
    WordListItem(entry.headword, entry.shortMeaning, onClick, Modifier.testTag("local_${entry.key}"))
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
            DictionaryEntryHeading(
                word.spelling, word.phonetic, null, word.id in uiState.savedWordIds, "save_word",
                onSave = { viewModel.saveWord(word) },
            ) {
                Pronunciation(word, viewModel, uiState.britishAccent)
                uiState.audioError?.let { AudioError(it) }
            }
            uiState.notice?.let { Text(it, color = Primary, style = MaterialTheme.typography.bodyMedium) }
            DictionaryMeanings(word.meanings.map { meaning ->
                DictionarySense(partOfSpeechLabel(meaning.partOfSpeech), meaning.text,
                    meaning.examples.ifEmpty { if (meaning.example.isBlank()) emptyList() else listOf(DictionaryExample(meaning.example, meaning.translation)) }, meaning.englishGlosses)
            })
            DictionaryEnglishMeanings(word.englishMeanings.map { DictionarySense(partOfSpeechLabel(it.partOfSpeech), it.text, it.examples) })
            DictionaryWordForms(word.forms)
            DictionaryUsageNotes(word.usageNotes, word.references)
            DictionarySupplements(word.supplements)
            if (word.related.isNotEmpty()) {
                LocalDictionaryRelated(word.related, word.id)
            } else {
                DictionaryRelatedTabs(uiState.relation, viewModel::loadConnections)
                uiState.connections.forEach { connection -> WordRow(connection.word, connection.word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(connection.word, LearningPage.DETAIL) }) }
                if (uiState.connectionsLoading) CenterLoading()
                else if (uiState.connections.isEmpty() && uiState.error == null) Text("Chưa có từ liên quan.", color = Muted, fontSize = 14.sp)
            }
            uiState.error?.let { ErrorText(it) { viewModel.openWord(word, uiState.previousPage) } }
        }
    }
}


@Composable private fun ColumnScope.LocalDetailScreen(entry: LocalDictionaryEntry, uiState: LearningUiState, viewModel: LearningViewModel) {
    val presentation = remember(entry) { presentLocalEntry(entry) }
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = DictionaryFont)) {
        Header("Từ điển", viewModel::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val direction = if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) "Anh–Việt" else "Việt–Anh"
            DictionaryEntryHeading(
                entry.headword, presentation.phonetic, direction, uiState.word?.id in uiState.savedWordIds, "save_local_word",
                onSave = { viewModel.saveLocalEntry(entry) },
            ) {
                LocalPronunciation(entry, uiState, viewModel)
            }
            uiState.notice?.let { Text(it, color = Primary, style = MaterialTheme.typography.bodyMedium) }
            uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            DictionaryMeanings(presentation.senses)
            DictionaryEnglishMeanings(presentation.englishSenses)
            DictionaryWordForms(presentation.forms)
            DictionaryUsageNotes(presentation.usageNotes, presentation.references)
            DictionarySupplements(entry.formattedWord?.supplements ?: presentation.supplements.filterNot { section ->
                when (section.title) {
                    "Định nghĩa tiếng Anh" -> presentation.englishSenses.isNotEmpty()
                    "Dạng động từ", "Dạng số nhiều", "Dạng so sánh" -> presentation.forms.isNotEmpty()
                    else -> false
                }
            })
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
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.clip(Radius).background(White).selectableGroup()) {
            listOf(true to "UK", false to "US").forEach { (accent, label) ->
                val selected = british == accent
                Box(
                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(Radius)
                        .background(if (selected) Primary else White)
                        .selectable(selected, role = Role.RadioButton) { viewModel.selectAccent(accent) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) OnPrimary else Ink, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        PronounceButton("Nghe", "play_pronunciation", AppIcon.Audio) { viewModel.speak(word, british) }
        PronounceButton("Chậm", "play_pronunciation_slow") { viewModel.speak(word, british, slow = true) }
    }
}

@Composable
private fun PronounceButton(label: String, tag: String, icon: AppIcon? = null, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag),
        shape = Radius, color = White, contentColor = Primary) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (icon != null) FallenIcon(icon, Modifier.size(18.dp), tint = Primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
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
