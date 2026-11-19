package com.fallen.presentation.features.decks

import com.fallen.presentation.features.learning.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    Header("Bộ từ hệ thống")
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Bạn muốn học gì?", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text("Những bộ từ gần với việc bạn làm hằng ngày.", color = Muted, fontSize = 14.sp)
            }
        }
        items(uiState.decks, key = { it.id }) { deck ->
            Row(Modifier.fillMaxWidth().clickable { viewModel.openDeck(deck) }, verticalAlignment = Alignment.CenterVertically) {
                val image = deck.image
                Asset(image, Modifier.size(100.dp, 108.dp).clip(RoundedCornerShape(12.dp)), deck.name, ContentScale.Crop)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(deck.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(deck.description, color = Muted, fontSize = 14.sp, lineHeight = 22.sp, maxLines = 2)
                    Text("${deck.topic.uppercase()} · ${deck.count} TỪ", color = Primary, fontSize = 12.sp)
                }
                Asset("77600.svg", Modifier.size(24.dp), "Mở bộ từ")
            }
        }
        if (uiState.busy) item { CenterLoading() }
        if (uiState.decks.isEmpty() && uiState.decksLoaded && uiState.error == null) item { EmptyState("Chưa có bộ từ", "Vui lòng thử lại sau.") }
        uiState.error?.let { item { ErrorText(it, viewModel::loadDecks) } }
    }
}

@Composable internal fun ColumnScope.DeckScreen(uiState: LearningUiState, viewModel: LearningViewModel, onChat: (() -> Unit)? = null) {
    val deck = uiState.deck ?: return
    Header(deck.name, viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        val image = deck.image
        Asset(image, Modifier.fillMaxWidth().height(190.dp).clip(Radius), deck.name, ContentScale.Crop)
        Text(deck.name, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(deck.description, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
        Text("${deck.topic.uppercase()} · ${deck.count} TỪ", color = Primary, fontSize = 12.sp)
        Text("Chọn cách bắt đầu", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        val canContinue = uiState.source?.nextWordId != null
        val canStart = !uiState.busy && !uiState.source?.words.isNullOrEmpty()
        ActionButton(if (canContinue) "Học tiếp" else "Học từ đầu", modifier = Modifier.testTag("start_study"), enabled = canStart,
            onClick = { viewModel.startDeck(if (canContinue) "CONTINUE" else "START_OVER") })
        if (canContinue) OutlineButton("Học từ đầu", enabled = canStart, onClick = { viewModel.startDeck("START_OVER") })
        onChat?.let { OutlineButton("Dùng từ trong hội thoại", onClick = it) }
        Text("Từ trong bộ", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        uiState.source?.words?.forEachIndexed { i, word -> WordRow(word,
            "${(i + 1).toString().padStart(2, '0')} · ${wordPreview(word.spelling, word.meanings.firstOrNull()?.text.orEmpty())}",
            onClick = { viewModel.openWord(word, LearningPage.DECK) }, secondaryAction = { viewModel.startDeck("FROM_WORD", word.id) }) }
        if (uiState.busy) CenterLoading()
        uiState.error?.let { ErrorText(it) { viewModel.openDeck(deck) } }
    }
}
