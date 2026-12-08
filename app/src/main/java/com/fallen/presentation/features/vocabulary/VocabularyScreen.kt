package com.fallen.presentation.features.vocabulary

import androidx.compose.foundation.BorderStroke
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
    var query by rememberSaveable { mutableStateOf("") }
    val canStudy = !uiState.busy && (uiState.savedCount?.let { it > 0 } ?: uiState.saved.any { it.available })
    val empty = uiState.savedLoaded && uiState.savedCount == 0
    val count = uiState.due?.items?.size
    val filtered = remember(uiState.saved, query) {
        val q = query.trim()
        if (q.isBlank()) uiState.saved else uiState.saved.filter { saved ->
            saved.word?.let { word ->
                word.spelling.contains(q, true) || word.meanings.any { it.text.contains(q, true) }
            } == true
        }
    }
    LaunchedEffect(query, uiState.savedCursor, uiState.busy, uiState.error) {
        if (query.isNotBlank() && uiState.savedCursor != null && !uiState.busy && uiState.error == null) {
            onMoreSaved()
        }
    }

    Header(
        title = "Đã lưu",
        trailing = uiState.savedCount?.let { savedTotal ->
            { StatusPill("$savedTotal từ đã lưu", tone = StatusTone.NEUTRAL) }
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
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        } else if (empty) {
            item {
                FallenCard(color = Tint) {
                    StatusPill("Kho từ của bạn", tone = StatusTone.INFO)
                    Text("Bắt đầu kho từ của bạn", color = Ink, style = MaterialTheme.typography.titleLarge)
                    Text("Lưu từ khi tra cứu để học lại tại đây.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    ActionButton("Tra cứu từ", onClick = onGoToSearch)
                }
            }
        } else if (uiState.savedLoaded) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = Radius,
                    color = Tint,
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                when {
                                    count == null -> "Ôn tập từ đã lưu"
                                    count > 0 -> "$count từ đến hạn"
                                    else -> "Chưa có từ đến hạn"
                                },
                                modifier = Modifier.weight(1f),
                                color = Ink,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StatusPill("Ôn tập hôm nay", tone = StatusTone.INFO)
                        }
                        Text(
                            when {
                                count == null -> "Kiểm tra những từ cần ôn hôm nay."
                                count > 0 -> "Ôn lại những từ này để ghi nhớ lâu hơn."
                                else -> "Bạn có thể học lại các từ đã lưu bất cứ lúc nào."
                            },
                            color = Muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (count == null || count > 0) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onOpenDue,
                                    enabled = canStudy,
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = primaryActionColors(),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        "Ôn tập",
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onStudySaved,
                                    enabled = canStudy,
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("study_saved"),
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, Primary.copy(alpha = 0.35f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = White,
                                        contentColor = Primary,
                                        disabledContentColor = Muted,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        "Học tất cả",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            ActionButton(
                                "Học từ đã lưu",
                                modifier = Modifier.testTag("study_saved"),
                                enabled = canStudy,
                                onClick = onStudySaved,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            item {
                FallenSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Tìm trong từ đã lưu",
                    inputTag = "saved_search",
                    clearTag = "saved_search_clear",
                    loading = query.isNotBlank() && (uiState.busy || uiState.savedCursor != null),
                    autoCorrect = false,
                )
                Spacer(Modifier.height(6.dp))
            }
            if (query.isNotBlank() && uiState.savedCursor != null) {
                item {
                    Text(
                        "Đang tải thêm từ để lọc...",
                        modifier = Modifier.padding(vertical = 4.dp).testTag("saved_filter_loading"),
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item { SectionHeading("Từ của bạn") }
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
            if (uiState.savedCursor != null && query.isBlank()) {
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("saved_${saved.wordId}")
                    .clickable(enabled = saved.available && word != null, role = Role.Button) {
                        word?.let(onOpen)
                    }
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    spelling,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val phonetic = word?.phonetic.orEmpty().takeIf { it.any(Char::isLetter) }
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
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
