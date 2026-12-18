package com.fallen.presentation.features.chat

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.ui.draw.clip
import com.fallen.presentation.theme.LocalStudyPreferences
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import com.fallen.presentation.components.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneOffset
import com.fallen.domain.model.ChatSession
import com.fallen.domain.model.ChatSummary
import com.fallen.domain.port.ChatRepository
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White

@Composable
internal fun ChatScreen(chat: ChatRepository, onBack: () -> Unit) {
    val model: ChatViewModel = viewModel { ChatViewModel(chat) }
    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    val session = model.session
    val summary = model.summary
    val canLeave = model.canGoBack
    val back: () -> Unit = {
        if (canLeave) {
            if (session != null) confirmEnd = true
            else if (model.back()) onBack()
        }
    }
    BackHandler(onBack = back)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().imePadding()) {
            val title = when {
                summary != null -> "Tổng kết"
                session != null -> "Hội thoại AI"
                model.showHistory -> "Lịch sử hội thoại"
                else -> "Luyện hội thoại AI"
            }
            Header(title, back, trailing = {
                if (session != null) {
                    TextButton({ confirmEnd = true }, enabled = canLeave) { Text(stringResource(R.string.ket_thuc)) }
                } else if (summary == null && !model.showHistory) {
                    IconButton(onClick = model::openHistory, enabled = !model.busy && !model.waitingForWrite, modifier = Modifier.testTag("chat_history")) {
                        FallenIcon(AppIcon.History, description = "Lịch sử hội thoại", tint = Primary)
                    }
                }
            })
            Column(Modifier.weight(1f).padding(horizontal = 24.dp)) {
                if (model.busy && model.pendingMessage == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                model.error?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                model.retry?.let { retry ->
                    TextButton(retry, Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.thu_lai))
                    }
                }
                when {
                    summary != null -> SummaryContent(summary, model)
                    session != null -> Conversation(model, session)
                    model.showHistory -> ChatHistoryContent(model)
                    else -> ChooseConversation(model)
                }
            }
        }
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text(stringResource(R.string.ket_thuc_hoi_thoai_question)) },
            text = { Text(stringResource(R.string.ban_co_the_xem_tong_ket)) },
            confirmButton = {
                TextButton({
                    confirmEnd = false
                    model.end()
                }, enabled = canLeave) { Text(stringResource(R.string.ket_thuc_va_xem_tong_ket)) }
            },
            dismissButton = { TextButton({ confirmEnd = false }) { Text(stringResource(R.string.tiep_tuc_luyen)) } },
        )
    }
    model.supplement?.let { words ->
        val extra = (minOf(5, words.spellings.size) - words.rememberedCount).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = model::dismissSupplement,
            title = { Text(stringResource(R.string.bo_sung_tu_de_luyen_question)) },
            text = { Text("Bạn đã ghi nhớ ${words.rememberedCount} từ trong bộ này. Bổ sung $extra từ để bắt đầu.") },
            confirmButton = { TextButton(model::confirmSupplement) { Text(stringResource(R.string.bo_sung_va_bat_dau)) } },
            dismissButton = { TextButton(model::dismissSupplement) { Text(stringResource(R.string.de_sau)) } },
        )
    }
}

@Composable
private fun ChooseConversation(model: ChatViewModel) {
    var deckMenu by rememberSaveable { mutableStateOf(false) }
    var randomSelection by rememberSaveable { mutableStateOf(false) }
    val canChoose = !model.busy && !model.waitingForWrite
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Bộ từ")
        Box(Modifier.fillMaxWidth()) {
            Surface(onClick = { deckMenu = true }, enabled = canChoose && model.decks.isNotEmpty(), modifier = Modifier.fillMaxWidth().testTag("chat_deck_picker"),
                shape = RoundedCornerShape(17.dp), color = White, border = BorderStroke(1.dp, Rule)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).background(Tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { FallenIcon(AppIcon.Decks, tint = Primary) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(model.deck?.name ?: "Chọn bộ từ", color = Ink, fontWeight = FontWeight.SemiBold)
                        model.deck?.topic?.takeIf { it.isNotBlank() && it != model.deck?.name }?.let { Text(it, color = Muted, fontSize = 12.sp) }
                    }
                    FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Primary)
                }
            }
            androidx.compose.material3.DropdownMenu(expanded = deckMenu, onDismissRequest = { deckMenu = false }) {
                model.decks.forEach { deck -> androidx.compose.material3.DropdownMenuItem(text = { Text(deck.name) }, onClick = { model.selectDeck(deck); deckMenu = false; randomSelection = false }) }
            }
        }
        SectionHeading("Tình huống")
        model.topics.forEach { topic ->
            val selected = model.topic?.id == topic.id
            Surface(onClick = { model.selectTopic(topic); randomSelection = false }, enabled = canChoose,
                modifier = Modifier.fillMaxWidth().testTag("chat_topic_${topic.id}"),
                shape = RoundedCornerShape(17.dp), color = if (selected) Tint else White,
                border = BorderStroke(1.dp, if (selected) Primary else Rule)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    topic.image?.let { image ->
                        Asset(image, Modifier.size(68.dp).clip(RoundedCornerShape(12.dp)), description = "Chủ đề ${topic.name}", scale = androidx.compose.ui.layout.ContentScale.Crop)
                    }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(topic.name, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.titleMedium)
                        if (selected) FallenIcon(AppIcon.Check, Modifier.size(20.dp), description = "Đã chọn", tint = Primary)
                    }
                    if (topic.context.isNotBlank()) Text(topic.context, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                }
            }
        }
        if (model.topics.size > 1) {
            OutlinedButton(onClick = {
                val alternatives = model.topics.filter { it.id != model.topic?.id }
                model.selectTopic((alternatives.ifEmpty { model.topics }).random())
                randomSelection = true
            }, enabled = canChoose, modifier = Modifier.testTag("chat_random_topic")) {
                FallenIcon(AppIcon.Shuffle, Modifier.size(18.dp), tint = Primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.chon_ngau_nhien), color = Primary)
            }
            if (randomSelection) Text("Đã chọn: ${model.topic?.name.orEmpty()}", color = Primary, fontSize = 12.sp)
        }
        if (!model.busy && model.error == null && (model.decks.isEmpty() || model.topics.isEmpty())) Text(stringResource(R.string.chua_co_bo_tu_hoac_tinh), color = Muted)
        ActionButton("Bắt đầu hội thoại", Modifier.testTag("chat_start").padding(top = 8.dp),
            enabled = canChoose && !model.limitReached && model.deck != null && model.topic != null, onClick = model::prepare)
    }
}

@Composable
private fun ColumnScope.Conversation(model: ChatViewModel, session: ChatSession) {
    val listState = rememberLazyListState()
    LaunchedEffect(model.pairs.size) {
        listState.scrollToItem(model.pairs.size * 2)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                model.topic?.name ?: "Hội thoại",
                Modifier.weight(1f),
                color = Ink,
                style = MaterialTheme.typography.titleLarge,
            )
            Text("${model.pairs.size}/15", color = Muted, style = MaterialTheme.typography.labelMedium)
        }
        if (session.words.isNotEmpty()) {
            Text(
                session.words.joinToString(" · "),
                Modifier.heightIn(max = 80.dp).verticalScroll(rememberScrollState()),
                color = Primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ChatBubble("AI", session.openingLine, false) }
        model.pairs.forEach { pair ->
            item(key = "learner-${pair.turnId}") { ChatBubble("Bạn", pair.learner, true) }
            item(key = "assistant-${pair.turnId}") { ChatBubble("AI", pair.assistant, false) }
        }
    }
    if (model.pendingMessage != null && model.busy) {
        SendingDots()
    }
    if (model.pairs.size >= 15) {
        Text(stringResource(R.string.chon_ket_thuc_de_xem_tong), Modifier.padding(vertical = 12.dp))
    } else if (!model.interrupted) {
        val canSend = !model.busy && model.retry == null
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                model.draft,
                model::type,
                Modifier.weight(1f).testTag("chat_input"),
                label = { Text(stringResource(R.string.viet_cau_tra_loi)) },
                shape = RoundedCornerShape(20.dp),
                maxLines = 3,
                enabled = canSend,
            )
            IconButton(model::send, enabled = canSend && model.draft.isNotBlank()) { FallenIcon(AppIcon.Next, description = "Gửi") }
        }
    }
}

@Composable
private fun ChatBubble(label: String, text: String, learner: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (learner) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(Modifier.fillMaxWidth(0.88f).wrapContentWidth(if (learner) Alignment.End else Alignment.Start),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (learner) 20.dp else 4.dp, bottomEnd = if (learner) 4.dp else 20.dp),
            color = if (learner) colors.primaryContainer else colors.surface) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun ColumnScope.ChatHistoryContent(model: ChatViewModel) {
    val history = model.history
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (history != null && history.items.isEmpty()) item { Text(stringResource(R.string.chua_co_hoi_thoai_nao)) }
        items(history?.items.orEmpty(), key = { it.id }) { summary ->
            Surface(
                onClick = { model.openSummary(summary.id) },
                enabled = !model.busy,
                modifier = Modifier.fillMaxWidth(),
                color = White,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, Rule),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(model.topicName(summary), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${dayLabel(summary.date)} · ${summary.turns} lượt · ${summary.mentionedWords} từ đã dùng",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (history?.cursor != null) item {
            OutlinedButton(model::loadMore, Modifier.fillMaxWidth(), enabled = !model.busy) { Text(stringResource(R.string.tai_them_tong_ket)) }
        }
    }
}

@Composable
private fun SummaryContent(summary: ChatSummary, model: ChatViewModel) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(model.topicName(summary), style = MaterialTheme.typography.headlineSmall)
        Text("${summary.turns}/15 lượt · ${summary.mentionedWords} từ đã dùng", color = Muted, style = MaterialTheme.typography.bodyMedium)
        Text(dayLabel(summary.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (summary.strengths.isNotEmpty()) {
            Text(stringResource(R.string.diem_tot), style = MaterialTheme.typography.titleMedium)
            summary.strengths.forEach { Text(it) }
        }
        if (summary.tips.isNotEmpty()) {
            Text(stringResource(R.string.goi_y_luyen_them), style = MaterialTheme.typography.titleMedium)
            summary.tips.forEach { Text(it) }
        } else if (summary.feedbackStatus == "UNAVAILABLE") {
            Text(stringResource(R.string.chua_tai_duoc_goi_y))
        } else if (summary.turns == 0) {
            Text(stringResource(R.string.chua_co_tin_nhan_duoc_luu))
        }
        ActionButton("Xem lịch sử tổng kết", onClick = model::openHistory)
    }
}

private fun ChatViewModel.topicName(summary: ChatSummary) =
    topics.firstOrNull { it.id == summary.topicId }?.name ?: "Hội thoại"

private fun dayLabel(value: String): String =
    runCatching { Instant.parse(value).atOffset(ZoneOffset.ofHours(7)).toLocalDate().toString() }
        .getOrDefault(value.take(10))

@Composable
private fun SendingDots() {
    val phase = if (LocalStudyPreferences.current.reduceMotion) null else rememberInfiniteTransition(label = "sending").animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1050, easing = LinearEasing)),
        label = "dot",
    )
    Row(
        modifier = Modifier.padding(vertical = 8.dp).semantics { contentDescription = "Đang gửi" },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { index ->
            Box(
                Modifier.size(6.dp).graphicsLayer {
                    alpha = if (phase == null || phase.value.toInt() == index) 1f else 0.35f
                }.background(Primary, CircleShape),
            )
        }
    }
}
