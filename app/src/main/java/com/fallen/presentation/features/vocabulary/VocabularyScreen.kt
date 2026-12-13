package com.fallen.presentation.features.vocabulary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.SavedWord
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*

@Composable
internal fun ColumnScope.SavedScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    SavedContent(
        uiState = uiState,
        onGoToSearch = { viewModel.navigate(LearningPage.SEARCH) },
        onOpenDue = { viewModel.navigate(LearningPage.DUE) },
        onStudySaved = { viewModel.startSaved("CONTINUE") },
        onMoreSaved = viewModel::moreSaved,
        onRefreshSaved = { viewModel.refreshSaved() },
        onOpenWord = { word -> viewModel.openWord(word, LearningPage.SAVED) },
        onSpeak = { word, british -> viewModel.speak(word, british) },
        onAskRemove = viewModel::askRemove,
    )
}

@Composable
internal fun ColumnScope.SavedContent(
    uiState: LearningUiState,
    onGoToSearch: () -> Unit,
    onOpenDue: () -> Unit,
    onStudySaved: () -> Unit,
    onMoreSaved: () -> Unit,
    onRefreshSaved: () -> Unit,
    onOpenWord: (Word) -> Unit,
    onSpeak: (Word, Boolean) -> Unit,
    onAskRemove: (SavedWord) -> Unit,
) {
    var order by rememberSaveable { mutableStateOf(SavedOrder.NEWEST) }
    var showSort by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val canStudy = !uiState.busy && (uiState.savedCount?.let { it > 0 } ?: uiState.saved.any { it.available })
    val empty = uiState.savedLoaded && uiState.savedCount == 0
    val count = uiState.due?.items?.size
    val filtered = remember(uiState.saved, query, order) {
        val q = query.trim()
        val matches = if (q.isBlank()) uiState.saved else uiState.saved.filter { saved ->
            saved.word?.let { word ->
                word.spelling.contains(q, true) || word.meanings.any { it.text.contains(q, true) }
            } == true
        }
        return@remember when (order) {
            SavedOrder.NEWEST -> matches
            SavedOrder.ALPHABETICAL -> matches.sortedBy { it.word?.spelling?.lowercase() }
            SavedOrder.LEVEL -> matches.sortedBy { it.reviewLevel ?: Int.MAX_VALUE }
        }
    }
    val loadAll = query.isNotBlank() || order != SavedOrder.NEWEST
    LaunchedEffect(query, order, uiState.savedCursor, uiState.busy, uiState.error) {
        if (loadAll && uiState.savedCursor != null && !uiState.busy && uiState.error == null) {
            onMoreSaved()
        }
    }

    Header(
        title = "Đã lưu",
        trailing = uiState.savedCount?.let { savedTotal ->
            { StatusPill("$savedTotal từ", tone = StatusTone.INFO) }
        },
    )
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().testTag("saved_list"),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
    ) {
        uiState.error?.let { err ->
            item {
                ErrorText(err, onRefreshSaved)
                Spacer(Modifier.height(12.dp))
            }
        }
        uiState.audioError?.let { err ->
            item {
                StatusBanner(
                    message = err,
                    tone = StatusTone.WARNING,
                    modifier = Modifier.testTag("saved_audio_error"),
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (!uiState.savedLoaded && uiState.saved.isEmpty() && uiState.error == null) {
            item {
                LearningListLoading("Đang tải từ đã lưu")
            }
        } else if (empty) {
            item {
                FallenCard(color = Tint) {
                    Text("Bắt đầu kho từ của bạn", color = Ink, style = MaterialTheme.typography.titleLarge)
                    Text("Lưu từ khi tra cứu để học lại tại đây.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    ActionButton("Tra cứu từ", onClick = onGoToSearch)
                }
            }
        } else if (uiState.savedLoaded) {
            if (count == null || count > 0) {
                item {
                    Surface(shape = Radius, color = Tint) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (count != null) {
                                    Text(count.toString(), color = Primary, style = MaterialTheme.typography.displayMedium)
                                }
                                Text(
                                    if (count == null) "Ôn tập" else "từ đến hạn ôn",
                                    Modifier.weight(1f),
                                    color = Ink,
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                ReviewCards()
                            }
                            ActionButton("Bắt đầu ôn", enabled = canStudy, trailingIcon = AppIcon.Next, onClick = onOpenDue)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            item {
                FallenSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Tìm từ hoặc nghĩa",
                    onSort = { showSort = true },
                    inputTag = "saved_search",
                    clearTag = "saved_search_clear",
                    loading = query.isNotBlank() && (uiState.busy || uiState.savedCursor != null),
                    autoCorrect = false,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        TextButton(onClick = { showSort = true }) {
                            Text(order.label, color = Muted)
                            FallenIcon(AppIcon.Down, Modifier.size(18.dp), tint = Muted)
                        }
                        DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                            SavedOrder.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        order = option
                                        showSort = false
                                    },
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = onStudySaved,
                        modifier = Modifier.testTag("study_saved"),
                        enabled = canStudy,
                    ) { Text("Học tất cả") }
                }
                HorizontalDivider(color = Rule)
            }
            if (loadAll && uiState.savedCursor != null) {
                item {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("saved_filter_loading"))
                }
            }
        }

        if (!empty) {
            itemsIndexed(filtered, key = { _, saved -> saved.wordId }) { index, saved ->
                SavedRow(
                    saved = saved,
                    britishAccent = uiState.britishAccent,
                    onOpen = onOpenWord,
                    onSpeak = onSpeak,
                    onRemove = { onAskRemove(saved) },
                    showDivider = index < filtered.lastIndex,
                )
            }
            if (query.isNotBlank() && filtered.isEmpty() && uiState.savedCursor == null && !uiState.busy) {
                item {
                    Spacer(Modifier.height(8.dp))
                    EmptyState(
                        title = "Không tìm thấy từ trong kho của bạn",
                        subtitle = "Thử nhập từ khóa khác hoặc xóa bộ lọc để xem toàn bộ từ đã lưu.",
                        icon = AppIcon.Search,
                        actionLabel = "Xóa bộ lọc",
                        onAction = { query = "" },
                    )
                }
            }
            if (uiState.savedCursor != null && !loadAll) {
                item {
                    Spacer(Modifier.height(12.dp))
                    OutlineButton(
                        label = "Xem thêm",
                        enabled = !uiState.busy,
                        loading = uiState.busy,
                        onClick = onMoreSaved,
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedRow(
    saved: SavedWord,
    britishAccent: Boolean,
    onOpen: (Word) -> Unit,
    onSpeak: (Word, Boolean) -> Unit,
    onRemove: () -> Unit,
    showDivider: Boolean = true,
) {
    val word = saved.word
    val spelling = word?.spelling ?: "Từ không còn khả dụng"
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("saved_${saved.wordId}")
                    .clickable(enabled = saved.available && word != null, role = Role.Button) {
                        word?.let(onOpen)
                    }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    spelling,
                    color = Ink,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val phonetic = word?.phonetic.orEmpty()
                    .split(" ")
                    .distinct()
                    .joinToString(" ")
                    .takeIf { it.any(Char::isLetter) }
                val part = word?.meanings.orEmpty()
                    .flatMap { it.partOfSpeech.split('/') }
                    .map { partOfSpeechLabel(it.trim()) }
                    .filter { it.any(Char::isLetter) }
                    .distinct()
                    .take(2)
                    .joinToString(" · ")
                val metadata = listOfNotNull(phonetic, part.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (metadata.isNotEmpty()) {
                    Text(metadata, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val meaning = if (saved.available) {
                    word?.meanings.orEmpty().map { it.text }.filter { it.isNotBlank() }.distinct().take(2).joinToString("; ")
                } else {
                    "Không thể mở chi tiết từ này"
                }
                if (meaning.isNotBlank()) {
                    Text(
                        meaning,
                        color = Ink,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                saved.reviewLevel?.takeIf { saved.available && it in 1..5 }?.let { level ->
                    Row(
                        Modifier.padding(top = 7.dp).semantics { contentDescription = "Mức ghi nhớ $level trên 5" },
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        repeat(5) { index ->
                            val color = if (index < level) Primary else Primary.copy(alpha = 0.2f)
                            Spacer(Modifier.size(20.dp, 5.dp).background(color, CircleShape))
                        }
                    }
                }
            }
            if (word != null && saved.available) {
                IconButton(
                    onClick = { onSpeak(word, britishAccent) },
                    modifier = Modifier.size(48.dp),
                ) {
                    FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe $spelling", tint = Primary)
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp).testTag("remove_saved_${saved.wordId}"),
            ) {
                FallenIcon(AppIcon.Saved, Modifier.size(21.dp), "Bỏ lưu $spelling", tint = Primary)
            }
        }
        if (showDivider) {
            HorizontalDivider(color = Rule)
        }
    }
}

private enum class SavedOrder(val label: String) {
    NEWEST("Mới nhất"),
    ALPHABETICAL("A–Z"),
    LEVEL("Mức nhớ thấp"),
}

@Composable
private fun ReviewCards() {
    val line = Primary
    val paper = White
    Canvas(Modifier.size(64.dp, 48.dp)) {
        val u = size.width / 64
        val edge = Stroke(1.8f * u)
        val card = Size(31 * u, 38 * u)
        val radius = androidx.compose.ui.geometry.CornerRadius(5 * u)
        rotate(-14f) {
            drawRoundRect(line, Offset(6 * u, 2 * u), card, radius, style = edge)
            drawLine(line, Offset(12 * u, 13 * u), Offset(29 * u, 13 * u), 2 * u)
            drawLine(line, Offset(12 * u, 20 * u), Offset(24 * u, 20 * u), 2 * u)
        }
        rotate(12f) {
            val origin = Offset(26 * u, 5 * u)
            drawRoundRect(paper, origin, card, radius)
            drawRoundRect(line, origin, card, radius, style = edge)
            val star = Path().apply {
                moveTo(42 * u, 13 * u)
                lineTo(45 * u, 20 * u)
                lineTo(53 * u, 21 * u)
                lineTo(47 * u, 26 * u)
                lineTo(49 * u, 34 * u)
                lineTo(42 * u, 30 * u)
                lineTo(35 * u, 34 * u)
                lineTo(37 * u, 26 * u)
                lineTo(31 * u, 21 * u)
                lineTo(39 * u, 20 * u)
                close()
            }
            drawPath(star, androidx.compose.ui.graphics.Color(0xFFFFC449))
        }
    }
}
