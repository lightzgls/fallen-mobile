package com.fallen.presentation.features.decks

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.*
import com.fallen.presentation.components.*
import com.fallen.presentation.components.lateLoading
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.LocalFallenBrandColors
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

@Composable
internal fun ColumnScope.DecksScreen(
    uiState: DecksUiState,
    viewModel: DecksViewModel,
    onOpenDeck: (Deck) -> Unit,
) {
    DecksContent(
        uiState = uiState,
        onRetryDecks = viewModel::loadDecks,
        onOpenDeck = onOpenDeck,
    )
}

@Composable
internal fun ColumnScope.DecksContent(
    uiState: DecksUiState,
    onRetryDecks: () -> Unit,
    onOpenDeck: (Deck) -> Unit,
) {
    Header(
        title = "Bộ từ",
        trailing = if (uiState.decks.isNotEmpty() || uiState.decksLoaded) {
            { StatusPill("${uiState.decks.size} bộ từ", tone = StatusTone.NEUTRAL) }
        } else null,
    )
    val featured = uiState.decks.firstOrNull { deck ->
        uiState.deckProgress[deck.id]?.let { it.studied > 0 && it.studied < it.total } == true
    }
    val remaining = uiState.decks.filter { it.id != featured?.id }
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (uiState.decksLoading && uiState.decks.isNotEmpty()) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.lateLoading().fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = Primary,
                    trackColor = Rule,
                )
            }
        }
        uiState.decksError?.let { error ->
            item {
                if (uiState.decks.isNotEmpty()) {
                    StatusBanner(
                        message = "$error Đang dùng bản đã lưu.",
                        tone = StatusTone.WARNING,
                        actionLabel = "Thử lại",
                        onAction = onRetryDecks,
                        modifier = Modifier.testTag("decks_offline_banner"),
                    )
                } else {
                    ErrorText(error, onRetryDecks)
                }
            }
        }
        if (uiState.decksLoading && uiState.decks.isEmpty()) {
            item {
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && !uiState.decksLoading && uiState.decksError == null) {
            item {
                EmptyState(
                    title = "Chưa có bộ từ",
                    subtitle = "Hãy thử tải lại hoặc quay lại sau.",
                    icon = AppIcon.Decks,
                    actionLabel = "Tải lại",
                    onAction = onRetryDecks,
                )
            }
        }
        featured?.let { deck ->
            item { SectionHeading("Đang học") }
            item(key = "featured_${deck.id}") {
                DeckShelfCard(
                    deck = deck,
                    progress = uiState.deckProgress[deck.id],
                    featured = true,
                    onClick = { onOpenDeck(deck) },
                )
            }
        }
        if (remaining.isNotEmpty()) {
            item { SectionHeading("Khám phá bộ từ") }
            items(remaining, key = { it.id }) { deck ->
                DeckShelfCard(
                    deck = deck,
                    progress = uiState.deckProgress[deck.id],
                    onClick = { onOpenDeck(deck) },
                )
            }
        }
    }
}

@Composable
private fun DeckShelfCard(
    deck: Deck,
    progress: DeckProgress?,
    featured: Boolean = false,
    onClick: () -> Unit,
) {
    FallenCard(
        modifier = Modifier.fillMaxWidth().testTag("deck_${deck.id}"),
        color = if (featured) Tint else White,
        onClick = onClick,
    ) {
        if (featured) {
            DeckCover(deck, Modifier.fillMaxWidth().height(136.dp), onTint = true)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!featured) {
                DeckCover(deck, Modifier.size(76.dp, 104.dp), onTint = false)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (deck.topic.isNotBlank()) {
                    Text(
                        deck.topic,
                        color = Primary,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    deck.name,
                    color = Ink,
                    style = if (featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (deck.description.isNotBlank()) {
                    Text(
                        deck.description,
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!featured) {
                FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
            }
        }
        DeckProgressBar(progress, deck.count)
        if (featured) {
            val brand = LocalFallenBrandColors.current
            // Keep CTA visual-only inside clickable card to avoid nested touch targets for TalkBack and taps.
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
                color = brand.action,
                contentColor = brand.onAction,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.tiep_tuc_hoc),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.width(8.dp))
                    FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = brand.onAction)
                }
            }
        }
    }
}

@Composable
private fun DeckCover(deck: Deck, modifier: Modifier, onTint: Boolean = false) {
    val container = if (onTint) White else SurfaceLow
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = container,
        border = if (onTint) BorderStroke(1.dp, Rule) else null,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (deck.image.isNullOrBlank()) {
                FallenIcon(AppIcon.Decks, Modifier.size(30.dp), tint = Primary)
            } else {
                Asset(
                    filename = deck.image,
                    modifier = Modifier.fillMaxSize(),
                    scale = ContentScale.Crop,
                    fallback = {
                        Box(
                            Modifier.fillMaxSize().background(container),
                            contentAlignment = Alignment.Center,
                        ) {
                            FallenIcon(AppIcon.Decks, Modifier.size(30.dp), tint = Primary)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DeckProgressBar(progress: DeckProgress?, fallbackTotal: Int, started: Boolean = false) {
    val total = progress?.total ?: fallbackTotal
    val label = when {
        progress == null -> "Tiến độ chưa có sẵn"
        total == 0 -> "Chưa có từ"
        progress.studied == 0 && started -> "Lượt học · 0/$total từ"
        progress.studied == 0 -> "Chưa bắt đầu"
        progress.studied >= total -> "Đã hoàn thành lượt học"
        else -> "Lượt học · ${progress.studied}/$total từ"
    }
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val targetFraction = progress?.fraction ?: 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reduceMotion) snap() else tween(260),
        label = "deck_progress",
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = Muted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$total từ",
                color = Primary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        LinearProgressIndicator(
            progress = { animatedFraction },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = Primary,
            trackColor = Rule,
        )
    }
}

@Composable
internal fun ColumnScope.DeckScreen(
    uiState: DecksUiState,
    viewModel: DecksViewModel,
    onBack: () -> Unit,
    onStartDeck: (String, String?) -> Unit,
    onOpenWord: (Word) -> Unit,
) {
    DeckContent(
        uiState = uiState,
        onBack = onBack,
        onRetryDeck = viewModel::openDeck,
        onStartDeck = onStartDeck,
        onOpenWord = onOpenWord,
        onPlayWord = { word -> viewModel.speak(word, uiState.britishAccent) },
        onDismissError = viewModel::clearError,
    )
}

@Composable
internal fun ColumnScope.DeckContent(
    uiState: DecksUiState,
    onBack: () -> Unit,
    onRetryDeck: (Deck) -> Unit,
    onStartDeck: (String, String?) -> Unit,
    onOpenWord: (Word) -> Unit,
    onPlayWord: (Word) -> Unit,
    onDismissError: () -> Unit,
) {
    val deck = uiState.deck ?: return
    var showAll by rememberSaveable(deck.id, deck.revisionId) { mutableStateOf(false) }
    var confirmRestart by remember(deck.id, deck.revisionId) { mutableStateOf(false) }
    val words = uiState.source?.words.orEmpty()
    val canContinue = uiState.source?.nextWordId != null
    val canStart = !uiState.busy && words.isNotEmpty()
    Header("Bộ từ", onBack)
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val progress = uiState.source?.nextWordId?.let { next ->
                words.indexOfFirst { it.id == next }.takeIf { it >= 0 }?.let { DeckProgress(it, words.size) }
            } ?: uiState.deckProgress[deck.id]
            DeckDetailHero(deck) {
                DeckProgressBar(progress, deck.count, started = canContinue)
            }
        }
        if (uiState.source == null && uiState.error != null) {
            item { ErrorText(uiState.error) { onRetryDeck(deck) } }
        }
        if (uiState.source == null && uiState.busy) {
            item { CenterLoading() }
        }
        item {
            ActionButton(
                label = if (canContinue) "Học tiếp" else "Học từ đầu",
                modifier = Modifier.testTag("start_study"),
                enabled = canStart,
                loading = uiState.busy && uiState.source != null,
                onClick = { onStartDeck(if (canContinue) "CONTINUE" else "START_OVER", null) },
            )
        }
        if (canContinue) {
            item {
                OutlineButton(
                    label = "Học lại từ đầu",
                    modifier = Modifier.testTag("restart_study"),
                    enabled = canStart,
                    onClick = { confirmRestart = true },
                )
            }
        }
        if (uiState.source != null && uiState.error != null) {
            item {
                StatusBanner(
                    message = uiState.error,
                    tone = StatusTone.ERROR,
                    actionLabel = "Đóng",
                    onAction = onDismissError,
                    modifier = Modifier.testTag("deck_action_error"),
                )
            }
        }
        uiState.audioError?.let { msg ->
            item {
                StatusBanner(
                    message = msg,
                    tone = StatusTone.WARNING,
                    modifier = Modifier.testTag("deck_audio_error"),
                )
            }
        }
        if (uiState.source != null) {
            item { DeckWordsHeading("Nội dung bộ từ", words.size) }
            if (words.isEmpty() && !uiState.busy && uiState.error == null) {
                item {
                    EmptyState(
                        title = "Bộ từ chưa có từ vựng",
                        subtitle = "Bộ từ này hiện chưa có từ nào để học.",
                        icon = AppIcon.Decks,
                        actionLabel = "Tải lại",
                        onAction = { onRetryDeck(deck) },
                    )
                }
            } else if (words.isNotEmpty()) {
                val visibleWords = if (showAll) words else words.take(3)
                itemsIndexed(visibleWords, key = { index, word -> "${word.id}:$index" }) { index, word ->
                    DeckWordRow(
                        word = word,
                        onOpen = { onOpenWord(word) },
                        onPlay = { onPlayWord(word) },
                        onStudy = { onStartDeck("FROM_WORD", word.id) },
                        showDivider = index < visibleWords.lastIndex,
                        studyEnabled = !uiState.busy,
                    )
                }
                if (words.size > 3) {
                    item {
                        OutlineButton(
                            label = if (showAll) "Thu gọn" else "Xem tất cả ${words.size} từ",
                            modifier = Modifier.testTag("deck_words_toggle"),
                            onClick = { showAll = !showAll },
                        )
                    }
                }
            }
        }
    }
    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text(stringResource(R.string.hoc_lai_tu_dau_question), color = Ink) },
            text = {
                Text(
                    stringResource(R.string.ban_se_mat_vi_tri_dang),
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRestart = false
                        onStartDeck("START_OVER", null)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.hoc_lai), color = Primary) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmRestart = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.de_sau), color = Ink) }
            },
        )
    }
}

@Composable
internal fun DeckDetailHero(deck: Deck, footer: @Composable ColumnScope.() -> Unit) {
    FallenCard(color = Tint) {
        DeckCover(deck, Modifier.fillMaxWidth().height(120.dp), onTint = true)
        StatusPill(
            label = deck.topic.ifBlank { "Từ vựng" },
            tone = StatusTone.INFO,
        )
        Text(
            deck.name,
            color = Ink,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
        )
        if (deck.description.isNotBlank()) {
            Text(
                deck.description,
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        footer()
    }
}

@Composable
internal fun DeckWordsHeading(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            color = Ink,
            style = MaterialTheme.typography.titleMedium,
        )
        StatusPill("$count từ", tone = StatusTone.NEUTRAL)
    }
}

@Composable
internal fun DeckWordRow(
    word: Word,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onStudy: () -> Unit,
    showDivider: Boolean = true,
    studyEnabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("word_${word.id}")
                    .clickable(role = Role.Button, onClickLabel = "Xem chi tiết ${word.spelling}", onClick = onOpen)
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    word.spelling,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (word.phonetic.any(Char::isLetter)) {
                    Text(
                        word.phonetic,
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                word.meanings.firstOrNull()?.text?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        color = Ink,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onPlay,
                modifier = Modifier.size(48.dp).testTag("play_word_${word.id}"),
            ) {
                FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe ${word.spelling}", tint = Primary)
            }
            IconButton(
                onClick = onStudy,
                enabled = studyEnabled,
                modifier = Modifier.size(48.dp).testTag("study_from_word_${word.id}"),
            ) {
                FallenIcon(
                    AppIcon.Play,
                    Modifier.size(20.dp),
                    "Học từ ${word.spelling}",
                    tint = if (studyEnabled) Primary else Muted,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = Rule)
        }
    }
}
