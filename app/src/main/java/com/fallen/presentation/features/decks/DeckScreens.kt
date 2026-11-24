package com.fallen.presentation.features.decks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Deck
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable internal fun ColumnScope.DecksScreen(
    uiState: LearningUiState,
    viewModel: LearningViewModel,
) {
    val minCardWidth = if (LocalDensity.current.fontScale >= 1.3f) 208.dp else 148.dp
    Header("Bộ từ", trailing = {
        if (uiState.decks.isNotEmpty()) {
            Text("${uiState.decks.size} bộ", color = Muted, style = MaterialTheme.typography.labelLarge)
        }
    })
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minCardWidth),
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(uiState.decks, key = { it.id }) { deck ->
            DeckLibraryCard(deck) { viewModel.openDeck(deck) }
        }
        if (uiState.busy) item(span = { GridItemSpan(maxLineSpan) }) { CenterLoading() }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && uiState.error == null) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyState("Chưa có bộ từ", "Vui lòng thử lại sau.") }
        }
        uiState.error?.let { error ->
            item(span = { GridItemSpan(maxLineSpan) }) { ErrorText(error, viewModel::loadDecks) }
        }
    }
}

@Composable
private fun DeckLibraryCard(deck: Deck, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        modifier = Modifier.testTag("deck_${deck.id}"),
        shape = Radius,
        color = White,
        border = BorderStroke(1.dp, Rule.copy(alpha = 0.72f)),
    ) {
        Column {
            DeckCover(deck.image, Modifier.fillMaxWidth().aspectRatio(1.5f))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    deck.name, color = Ink, style = MaterialTheme.typography.titleMedium,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Text(deck.metadata, color = Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun ColumnScope.DeckScreen(uiState: LearningUiState, viewModel: LearningViewModel, onChat: (() -> Unit)? = null) {
    val deck = uiState.deck ?: return
    val source = uiState.source
    val words = source?.words.orEmpty()
    val nextWordId = source?.nextWordId
    val nextWord = words.firstOrNull { it.id == nextWordId }
    val canStart = !uiState.busy && words.isNotEmpty()
    Header("Bộ từ", viewModel::back)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DeckIntroduction(deck)
        if (nextWordId != null || onChat != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (nextWordId != null) {
                    TextButton(onClick = { viewModel.startDeck("START_OVER") }, enabled = canStart) {
                        Text("Học lại từ đầu")
                    }
                }
                onChat?.let { TextButton(onClick = it) { Text("Luyện hội thoại") } }
            }
        }
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it) { viewModel.openDeck(deck) } }
        if (words.isNotEmpty()) {
            SectionHeading("Nội dung bộ từ")
            FallenCard {
                words.forEachIndexed { index, word ->
                    val meaning = wordPreview(word.spelling, word.meanings.firstOrNull()?.text.orEmpty())
                    WordRow(
                        word, "${(index + 1).toString().padStart(2, '0')} · $meaning",
                        onClick = { viewModel.openWord(word, LearningPage.DECK) },
                        secondaryAction = { viewModel.startDeck("FROM_WORD", word.id) },
                    )
                }
            }
        } else if (source != null && !uiState.busy && uiState.error == null) {
            EmptyState("Bộ từ chưa có mục từ", "Bạn có thể chọn một bộ từ khác để học.")
        }
    }
    Column(
        Modifier.fillMaxWidth().background(Paper).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (nextWord != null) {
            Text(
                "Tiếp theo · ${nextWord.spelling}",
                color = Muted, style = MaterialTheme.typography.labelMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        ActionButton(
            if (nextWordId != null) "Học tiếp" else "Học từ đầu",
            modifier = Modifier.testTag("start_study"),
            enabled = canStart,
            onClick = { viewModel.startDeck(if (nextWordId != null) "CONTINUE" else "START_OVER") },
        )
    }
}

@Composable
private fun DeckIntroduction(deck: Deck) {
    Surface(shape = Radius, color = White, border = BorderStroke(1.dp, Rule)) {
        Column {
            DeckCover(deck.image, Modifier.fillMaxWidth().aspectRatio(2f))
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    deck.name, Modifier.semantics { heading() },
                    color = Ink, style = MaterialTheme.typography.headlineMedium,
                )
                Text(deck.metadata, color = Primary, style = MaterialTheme.typography.labelLarge)
                if (deck.description.isNotBlank()) {
                    Text(deck.description, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun DeckCover(image: String?, modifier: Modifier) {
    Box(modifier.background(Tint), contentAlignment = Alignment.Center) {
        Asset(image, Modifier.matchParentSize(), scale = ContentScale.Crop, fallback = {
            FallenIcon(AppIcon.Decks, Modifier.size(36.dp), tint = Primary)
        })
    }
}

private val Deck.metadata: String
    get() = if (topic.isBlank()) "$count từ" else "$topic · $count từ"
