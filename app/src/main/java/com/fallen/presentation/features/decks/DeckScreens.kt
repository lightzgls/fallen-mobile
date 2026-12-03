package com.fallen.presentation.features.decks

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.*
import com.fallen.presentation.components.*

@Composable internal fun ColumnScope.DecksScreen(
    uiState: LearningUiState,
    viewModel: LearningViewModel,
) {
    Header("Bộ từ", trailing = { Text(uiState.decks.size.toString(), color = Muted, fontSize = 14.sp) })
    val featured = uiState.decks.firstOrNull { deck ->
        uiState.deckProgress[deck.id]?.let { it.studied > 0 && it.studied < it.total } == true
    }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Text("Chọn những từ bạn muốn dùng trong cuộc sống.", color = Muted, fontSize = 14.sp, lineHeight = 22.sp) }
        featured?.let { deck ->
            item { SectionHeading("Đang học") }
            item(key = deck.id) {
                DeckShelfCard(deck, uiState.deckProgress[deck.id], featured = true, onClick = { viewModel.openDeck(deck) })
            }
        }
        if (uiState.decks.any { it.id != featured?.id }) item { SectionHeading("Khám phá bộ từ") }
        items(uiState.decks.filter { it.id != featured?.id }, key = { it.id }) { deck ->
            DeckShelfCard(deck, uiState.deckProgress[deck.id], onClick = { viewModel.openDeck(deck) })
        }
        if (uiState.decksLoading && uiState.decks.isEmpty()) item { CenterLoading() }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && !uiState.decksLoading && uiState.decksError == null) {
            item { EmptyState("Chưa có bộ từ", "Vui lòng thử lại sau.") }
        }
        uiState.decksError?.let { item { ErrorText(it, viewModel::loadDecks) } }
    }
}

@Composable private fun DeckShelfCard(deck: Deck, progress: DeckProgress?, featured: Boolean = false, onClick: () -> Unit) {
    FallenCard(Modifier.fillMaxWidth().testTag("deck_${deck.id}"), color = if (featured) Tint else White, onClick = onClick) {
        if (featured) DeckCover(deck, Modifier.fillMaxWidth().height(128.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!featured) DeckCover(deck, Modifier.width(76.dp).height(106.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (deck.topic.isNotBlank()) Text(deck.topic, color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(deck.name, color = Ink, fontSize = if (featured) 24.sp else 18.sp, lineHeight = if (featured) 30.sp else 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (deck.description.isNotBlank()) Text(deck.description, color = Muted, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!featured) FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
        }
        DeckProgressBar(progress, deck.count)
        if (featured) ActionButton("Tiếp tục học", onClick = onClick)
    }
}

@Composable private fun DeckCover(deck: Deck, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Tint), contentAlignment = Alignment.Center) {
        if (deck.image.isNullOrBlank()) FallenIcon(AppIcon.Decks, Modifier.size(30.dp), tint = Primary)
        else Asset(deck.image, Modifier.fillMaxSize(), scale = ContentScale.Crop)
    }
}

@Composable private fun DeckProgressBar(progress: DeckProgress?, fallbackTotal: Int, started: Boolean = false) {
    val total = progress?.total ?: fallbackTotal
    val label = when {
        progress == null -> "Tiến độ chưa có sẵn"
        total == 0 -> "Chưa có từ"
        progress.studied == 0 && started -> "Lượt học · 0/$total từ"
        progress.studied == 0 -> "Chưa bắt đầu"
        progress.studied >= total -> "Đã hoàn thành lượt học"
        else -> "Lượt học · ${progress.studied}/$total từ"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text("$total từ", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    androidx.compose.material3.LinearProgressIndicator(
        progress = { progress?.fraction ?: 0f },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
        color = Primary, trackColor = Rule,
    )
}

@Composable internal fun ColumnScope.DeckScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val deck = uiState.deck ?: return
    var showAll by androidx.compose.runtime.saveable.rememberSaveable(deck.id, deck.revisionId) { mutableStateOf(false) }
    var confirmRestart by remember(deck.id, deck.revisionId) { mutableStateOf(false) }
    val words = uiState.source?.words.orEmpty()
    val canContinue = uiState.source?.nextWordId != null
    val canStart = !uiState.busy && words.isNotEmpty()
    Header("Bộ từ", viewModel::back)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val progress = uiState.source?.nextWordId?.let { next ->
                words.indexOfFirst { it.id == next }.takeIf { it >= 0 }?.let { DeckProgress(it, words.size) }
            } ?: uiState.deckProgress[deck.id]
            DeckDetailHero(deck) {
                DeckProgressBar(progress, deck.count, started = canContinue)
            }
        }
        item {
            ActionButton(if (canContinue) "Học tiếp" else "Học từ đầu", modifier = Modifier.testTag("start_study"), enabled = canStart,
                onClick = { viewModel.startDeck(if (canContinue) "CONTINUE" else "START_OVER") })
        }
        if (canContinue) item {
            OutlineButton("Học lại từ đầu", modifier = Modifier.testTag("restart_study"), enabled = canStart, onClick = { confirmRestart = true })
        }
        item { DeckWordsHeading("Nội dung bộ từ", uiState.source?.words?.size ?: deck.count) }
        items(if (showAll) words else words.take(3), key = { it.id }) { word ->
            DeckWordRow(word, { viewModel.openWord(word, LearningPage.DECK) },
                { viewModel.speak(word, uiState.britishAccent) }, { viewModel.startDeck("FROM_WORD", word.id) })
        }
        if (words.size > 3) item {
            OutlineButton(if (showAll) "Thu gọn" else "Xem tất cả ${words.size} từ", modifier = Modifier.testTag("deck_words_toggle"), onClick = { showAll = !showAll })
        }
        if (uiState.busy) item { CenterLoading() }
        uiState.error?.let { item { ErrorText(it) { viewModel.openDeck(deck) } } }
        uiState.audioError?.let { item { Text(it, color = Muted, fontSize = 12.sp) } }
    }
    if (confirmRestart) AlertDialog(
        onDismissRequest = { confirmRestart = false },
        title = { Text("Học lại từ đầu?") },
        text = { Text("Lượt học này sẽ bắt đầu lại từ từ đầu tiên. Vị trí học tiếp hiện tại sẽ được thay thế.") },
        confirmButton = { TextButton(onClick = { confirmRestart = false; viewModel.startDeck("START_OVER") }) { Text("Học lại") } },
        dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Để sau") } },
    )
}

@Composable internal fun DeckDetailHero(deck: Deck, footer: @Composable ColumnScope.() -> Unit) {
    FallenCard(color = Tint) {
        DeckCover(deck, Modifier.fillMaxWidth().height(160.dp))
        Text(deck.topic.ifBlank { "TỪ VỰNG" }.uppercase(), color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(deck.name, color = Ink, fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 38.sp)
        if (deck.description.isNotBlank()) Text(deck.description, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
        footer()
    }
}

@Composable internal fun DeckWordsHeading(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("$count từ", color = Muted, fontSize = 12.sp)
    }
}

@Composable internal fun DeckWordRow(word: Word, onOpen: () -> Unit, onPlay: () -> Unit, onStudy: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).testTag("word_${word.id}").clickable(role = Role.Button, onClick = onOpen).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(word.spelling, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (word.phonetic.any(Char::isLetter)) Text(word.phonetic, color = Muted, fontSize = 12.sp)
            word.meanings.firstOrNull()?.text?.takeIf { it.isNotBlank() }?.let { Text(it, color = Ink, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        IconButton(onClick = onPlay) { FallenIcon(AppIcon.Audio, Modifier.size(21.dp), "Nghe ${word.spelling}", tint = Primary) }
        IconButton(onClick = onStudy, modifier = Modifier.testTag("study_from_word_${word.id}")) { FallenIcon(AppIcon.Play, Modifier.size(20.dp), "Học từ ${word.spelling}", tint = Muted) }
    }
    HorizontalDivider(color = Rule)
}
