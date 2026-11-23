package com.fallen.presentation.features.decks

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*

@Composable internal fun ColumnScope.DecksScreen(
    uiState: LearningUiState,
    viewModel: LearningViewModel,
) {
    Header("Bộ từ", trailing = { Text(uiState.decks.size.toString(), color = Muted, fontSize = 14.sp) })
    LazyVerticalGrid(columns = GridCells.Adaptive(148.dp), modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(uiState.decks, key = { it.id }) { deck ->
            FallenCard(Modifier.testTag("deck_${deck.id}"), onClick = { viewModel.openDeck(deck) }) {
                Box(Modifier.fillMaxWidth().height(84.dp).background(Tint, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    if (deck.image.isNullOrBlank()) {
                        FallenIcon(AppIcon.Decks, Modifier.size(36.dp), tint = Primary)
                    } else {
                        Asset(deck.image, Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)), scale = ContentScale.Crop)
                    }
                }
                Text(deck.name, Modifier.heightIn(min = 48.dp), color = Ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (deck.topic.isNotBlank()) Text(deck.topic, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${deck.count} từ", color = Primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (uiState.busy) item(span = { GridItemSpan(maxLineSpan) }) { CenterLoading() }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && uiState.error == null) item(span = { GridItemSpan(maxLineSpan) }) { EmptyState("Chưa có bộ từ", "Vui lòng thử lại sau.") }
        uiState.error?.let { item(span = { GridItemSpan(maxLineSpan) }) { ErrorText(it, viewModel::loadDecks) } }
    }
}

@Composable internal fun ColumnScope.DeckScreen(uiState: LearningUiState, viewModel: LearningViewModel, onChat: (() -> Unit)? = null) {
    val deck = uiState.deck ?: return
    Header("Bộ từ", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FallenCard(color = Tint) {
            Text(deck.topic.ifBlank { "TỪ VỰNG" }.uppercase(), color = Primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(deck.name, color = Ink, fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 38.sp)
            if (deck.description.isNotBlank()) Text(deck.description, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
            Text("${deck.count} từ trong bộ", color = Primary, fontSize = 14.sp)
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
