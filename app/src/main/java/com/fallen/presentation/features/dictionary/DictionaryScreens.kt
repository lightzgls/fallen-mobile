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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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

internal fun searchResultStatus(history: Boolean, count: Int, searching: Boolean, hasMore: Boolean, failed: Boolean): String = when {
    history -> "Tra gần đây"
    searching && count == 0 -> "Đang tìm…"
    failed && count == 0 -> "Chưa tải được kết quả"
    searching && hasMore -> "$count mục đã tải · đang tải thêm"
    else -> "$count kết quả"
}
@Composable internal fun ColumnScope.SearchScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp)) { RootTitle("Tra cứu") }
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
        SearchInput(uiState.query, viewModel::setQuery)
        Spacer(Modifier.height(20.dp))
        val history = uiState.query.isBlank()
        val count = uiState.localSearchItems.size + uiState.searchItems.size
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            val resultStatus = searchResultStatus(history, count, uiState.searching, uiState.searchCursor != null, uiState.error != null)
            Text(resultStatus, Modifier.weight(1f).testTag("search_result_count"),
                color = if (history) Ink else Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (history && uiState.history.isNotEmpty()) TextButton(onClick = viewModel::askClearHistory) {
                Text("Xóa lịch sử", color = Muted, fontSize = 12.sp)
            }
        }
        val mixedDirections = uiState.localSearchItems.map { it.direction }.distinct().size > 1
        val exactQuery = exactSearchKey(uiState.query)
        val exactLocal = uiState.localSearchItems.filter { exactSearchKey(it.headword) == exactQuery }
        val otherLocal = uiState.localSearchItems.filterNot { exactSearchKey(it.headword) == exactQuery }
        val exactWords = uiState.searchItems.filter { exactSearchKey(it.spelling) == exactQuery }
        val otherWords = uiState.searchItems.filterNot { exactSearchKey(it.spelling) == exactQuery }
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
                if (exactLocal.isNotEmpty() || exactWords.isNotEmpty()) item {
                    Text("Khớp chính xác", Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { heading() },
                        color = Muted, style = MaterialTheme.typography.labelLarge)
                }
                items(exactLocal, key = { "local_${it.key}" }) { entry -> LocalSearchResultRow(entry, mixedDirections, uiState, viewModel) }
                items(exactWords, key = { "word_${it.id}" }) { word -> SearchWordRow(word, viewModel) { viewModel.openWord(word, LearningPage.SEARCH) } }
                if ((exactLocal.isNotEmpty() || exactWords.isNotEmpty()) && (otherLocal.isNotEmpty() || otherWords.isNotEmpty())) item {
                    Text("Kết quả khác", Modifier.padding(top = 8.dp, bottom = 8.dp).semantics { heading() },
                        color = Muted, style = MaterialTheme.typography.labelLarge)
                }
                items(otherLocal, key = { "local_${it.key}" }) { entry -> LocalSearchResultRow(entry, mixedDirections, uiState, viewModel) }
                items(otherWords, key = { "word_${it.id}" }) { word -> SearchWordRow(word, viewModel) { viewModel.openWord(word, LearningPage.SEARCH) } }
                if (uiState.searchCursor != null) item { OutlineButton(if (uiState.searching) "Đang tải..." else "Xem thêm", onClick = viewModel::moreSearch) }
            }
            uiState.error?.let { item { ErrorText(it) { viewModel.setQuery(uiState.query) } } }
            uiState.audioError?.let { item { Text(it, color = Muted, fontSize = 12.sp) } }
        }
    }
}

@Composable
private fun LocalSearchResultRow(entry: LocalDictionaryEntry, mixedDirections: Boolean, uiState: LearningUiState, viewModel: LearningViewModel) {
    val word = entry.formattedWord
    SearchResultRow(entry.headword, entry.phonetic,
        searchPartsOfSpeech(word?.meanings.orEmpty()),
        word?.meanings.orEmpty().map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; ").ifBlank { entry.shortMeaning },
        Modifier.testTag("local_${entry.key}"),
        if (mixedDirections) if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) "Anh–Việt" else "Việt–Anh" else null,
        onClick = { viewModel.openLocalEntry(entry, LearningPage.SEARCH) },
        onAudio = if (entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) ({ viewModel.speak(word ?: Word(entry.key, 1, entry.headword), uiState.britishAccent) }) else null)
}

private fun exactSearchKey(value: String): String =
    java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT)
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
            DictionaryMeanings(word.meanings.map { meaning ->
                DictionarySense(partOfSpeechLabel(meaning.partOfSpeech), meaning.text,
                    meaning.examples.ifEmpty { if (meaning.example.isBlank()) emptyList() else listOf(DictionaryExample(meaning.example, meaning.translation)) }, meaning.englishGlosses)
            })
            DictionaryWordForms(word.forms)
            DictionaryEnglishMeanings(word.englishMeanings.map { DictionarySense(partOfSpeechLabel(it.partOfSpeech), it.text, it.examples) })
            DictionaryUsageNotes(word.usageNotes, word.references)
            if (word.related.isNotEmpty()) {
                LocalDictionaryRelated(word.related, word.id)
            } else {
                DictionaryRelatedTabs(uiState.relation, onSelect = viewModel::loadConnections)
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
            if (entry.direction == DictionaryDirection.VIETNAMESE_ENGLISH) {
                Text("Việt–Anh", color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            uiState.notice?.let { Text(it, color = Green, fontSize = 13.sp) }
            uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            if (presentation.phonetic.isNotBlank()) Text(presentation.phonetic, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
            LocalPronunciation(entry, uiState, viewModel)
            DictionaryMeanings(presentation.senses)
            DictionaryWordForms(presentation.forms)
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
    var slow by androidx.compose.runtime.saveable.rememberSaveable(word.id) { mutableStateOf(false) }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(true to "UK", false to "US").forEach { (accent, label) ->
            Row(Modifier.heightIn(min = 48.dp).clip(Radius).background(if (accent == british) Tint else White)
                .border(1.dp, if (accent == british) Primary else Rule, Radius)
                .clickable(role = Role.Button, onClickLabel = "Nghe giọng $label") {
                    viewModel.speak(word, accent, slow)
                }.testTag(if (accent) "play_pronunciation_uk" else "play_pronunciation_us")
                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FallenIcon(AppIcon.Audio, Modifier.size(18.dp), tint = Primary)
                Text(label, color = Primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Row(Modifier.heightIn(min = 48.dp).clip(Radius).border(1.dp, if (slow) Primary else Rule, Radius)
            .background(if (slow) Primary else Color.Transparent)
            .selectable(selected = slow, role = Role.Checkbox) { slow = !slow }
            .testTag("play_pronunciation_slow").padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nghe chậm", color = if (slow) OnPrimary else Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable internal fun QuickLearningPopup(uiState: LearningUiState, viewModel: LearningViewModel, onClose: () -> Unit, onSignIn: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = Color.Transparent) {
        Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 520.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("fallEN · Tra nhanh", Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) { FallenIcon(AppIcon.Close, Modifier.size(21.dp), "Đóng tra cứu nhanh", tint = Primary) }
                }
                SearchInput(uiState.query, viewModel::setQuery)
                val entry = uiState.localEntry
                val word = uiState.word
                when {
                    uiState.wordUnavailable -> EmptyState("Mục từ không còn khả dụng", "Hãy thử tra cứu một từ khác.")
                    entry != null || word != null -> {
                        val title = entry?.headword ?: word!!.spelling
                        val phonetic = entry?.phonetic ?: word?.phonetic.orEmpty()
                        val senses = if (entry != null) remember(entry) { presentLocalEntry(entry).senses } else word!!.meanings.map { meaning ->
                            DictionarySense(partOfSpeechLabel(meaning.partOfSpeech), meaning.text,
                                meaning.examples.ifEmpty { if (meaning.example.isBlank()) emptyList() else listOf(DictionaryExample(meaning.example, meaning.translation)) }, meaning.englishGlosses)
                        }
                        val saved = word != null && word.id in uiState.savedWordIds
                        val scroll = rememberScrollState()
                        Column(Modifier.weight(1f).verticalScroll(scroll).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 30.sp, lineHeight = 38.sp)
                                    if (uiState.quickMatchedForm) Text("Dạng gốc của “${uiState.query.trim()}”", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                }
                                IconButton(onClick = { if (entry != null) viewModel.saveLocalEntry(entry) else if (word != null) viewModel.saveWord(word) },
                                    enabled = !saved && !uiState.busy, modifier = Modifier.size(48.dp).background(if (saved) Tint else White, RoundedCornerShape(13.dp))
                                        .testTag(if (entry != null) "save_local_word" else "save_word")) {
                                    FallenIcon(if (saved) AppIcon.Saved else AppIcon.Bookmark, Modifier.size(21.dp), if (saved) "Đã lưu" else "Lưu từ", tint = Primary)
                                }
                            }
                            if (phonetic.any(Char::isLetter)) Text(phonetic, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                            if (entry == null || entry.direction == DictionaryDirection.ENGLISH_VIETNAMESE) {
                                val speechWord = word ?: remember(entry?.key) { Word(entry?.key.orEmpty(), 1, title) }
                                QuickPronunciation(speechWord, viewModel)
                            }
                            uiState.audioError?.let { AudioError(it) }
                            androidx.compose.material3.HorizontalDivider(color = Rule)
                            senses.forEachIndexed { index, sense ->
                                if (sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)) {
                                    Text(sense.label.uppercase(), Modifier.padding(top = 4.dp), color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (senses.size > 1) Text("${index + 1}.", color = Muted, fontSize = 12.sp, lineHeight = 21.sp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(sense.text, color = Ink, fontSize = 14.sp, lineHeight = 21.sp)
                                        sense.englishGlosses.forEach { Text(it, color = Muted, fontSize = 13.sp, lineHeight = 20.sp) }
                                        sense.examples.forEach { example ->
                                            if (example.text.isNotBlank()) Text(example.text, color = Ink, fontSize = 13.sp, lineHeight = 20.sp)
                                            if (example.translation.isNotBlank()) Text(example.translation, color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                                        }
                                    }
                                }
                            }
                            if (entry == null) uiState.searchItems.filter { it.id != word?.id }.forEach { other ->
                                WordRow(other, other.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(other) })
                            }
                            uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                        }
                        if (scroll.canScrollForward) Text("Cuộn để xem thêm", color = Muted, fontSize = 12.sp)
                    }
                    uiState.error != null -> ErrorText(uiState.error) { viewModel.setQuery(uiState.query) }
                    uiState.searching || uiState.searchItems.isNotEmpty() -> CenterLoading()
                    uiState.query.isBlank() -> EmptyState("Tra nhanh", "Nhập từ để xem nghĩa và phát âm.")
                    else -> EmptyState("Không tìm thấy từ", "Thử nhập cách viết khác.")
                }
                uiState.notice?.let { Text(it, color = Green, fontSize = 12.sp) }
            }
        }
    }
}

@Composable private fun QuickPronunciation(word: Word, viewModel: LearningViewModel) {
    var slow by androidx.compose.runtime.saveable.rememberSaveable(word.id) { mutableStateOf(false) }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(true to "UK", false to "US").forEach { (accent, label) ->
            Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Tint)
                .clickable(role = Role.Button, onClickLabel = "Nghe giọng $label") { viewModel.speak(word, accent, slow) }
                .testTag(if (accent) "quick_audio_uk" else "quick_audio_us").padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                FallenIcon(AppIcon.Audio, Modifier.size(16.dp), tint = Primary)
                Text(label, color = Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, if (slow) Primary else Rule, RoundedCornerShape(22.dp))
            .background(if (slow) Primary else Color.Transparent).selectable(slow, role = Role.Checkbox) { slow = !slow }
            .testTag("quick_slow").padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FallenIcon(AppIcon.Speed, Modifier.size(16.dp), if (slow) "Tắt nghe chậm" else "Bật nghe chậm", tint = if (slow) OnPrimary else Muted)
            Text("0.75×", color = if (slow) OnPrimary else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
