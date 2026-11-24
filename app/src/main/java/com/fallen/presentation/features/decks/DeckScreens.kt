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
        if (uiState.busy) item { CenterLoading() }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && uiState.error == null) item { EmptyState("Chưa có bộ từ", "Vui lòng thử lại sau.") }
        uiState.error?.let { item { ErrorText(it, viewModel::loadDecks) } }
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

@Composable private fun DeckProgressBar(progress: DeckProgress?, fallbackTotal: Int) {
    val total = progress?.total ?: fallbackTotal
    val label = when {
        progress == null -> "Tiến độ chưa có sẵn"
        total == 0 -> "Chưa có từ"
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

@Composable internal fun ColumnScope.DeckScreen(uiState: LearningUiState, viewModel: LearningViewModel, onChat: (() -> Unit)? = null) {
    val deck = uiState.deck ?: return
    Header("Bộ từ", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FallenCard(color = Tint) {
            DeckCover(deck, Modifier.fillMaxWidth().height(160.dp))
            Text(deck.topic.ifBlank { "TỪ VỰNG" }.uppercase(), color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(deck.name, color = Ink, fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 38.sp)
            if (deck.description.isNotBlank()) Text(deck.description, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
            DeckProgressBar(uiState.deckProgress[deck.id], deck.count)
        }
        val canContinue = uiState.source?.nextWordId != null
        val canStart = !uiState.busy && !uiState.source?.words.isNullOrEmpty()
        ActionButton(if (canContinue) "Học tiếp" else "Học từ đầu", modifier = Modifier.testTag("start_study"), enabled = canStart,
            onClick = { viewModel.startDeck(if (canContinue) "CONTINUE" else "START_OVER") })
        if (canContinue) TextButton(onClick = { viewModel.startDeck("START_OVER") }, enabled = canStart) { Text("Học lại từ đầu", color = Primary) }
        onChat?.let { TextButton(onClick = it) { Text("Luyện hội thoại", color = Primary) } }
        SectionHeading("Nội dung bộ từ")
        FallenCard {
        uiState.source?.words?.forEachIndexed { i, word -> WordRow(word,
            "${(i + 1).toString().padStart(2, '0')} · ${wordPreview(word.spelling, word.meanings.firstOrNull()?.text.orEmpty())}",
            onClick = { viewModel.openWord(word, LearningPage.DECK) }, secondaryAction = { viewModel.startDeck("FROM_WORD", word.id) }) }
        }
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it) { viewModel.openDeck(deck) } }
    }
}
