package com.fallen.presentation.features.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import com.fallen.presentation.components.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.presentation.theme.LocalFallenBrandColors
import java.time.Instant
import java.time.ZoneOffset

@Composable
internal fun ChatScreen(learning: FirebaseLearningStore, onBack: () -> Unit) {
    val model: ChatViewModel = viewModel { ChatViewModel(ChatStore(learning)) }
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
                    model.showHistory -> "Lịch sử"
                    else -> "Luyện hội thoại AI"
                }
            Header(title, back, trailing = {
                if (session != null) {
                    TextButton({ confirmEnd = true }, enabled = canLeave) { Text("Kết thúc") }
                }
            })
            Column(Modifier.weight(1f).padding(horizontal = 24.dp)) {
            if (model.busy && model.pendingMessage == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (model.error != null || model.retry != null) {
                ErrorText(model.error ?: "Chưa hoàn tất thao tác.", model.retry)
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
            title = { Text("Kết thúc hội thoại?") },
            text = { Text("Bạn có thể xem lại tổng kết của các lượt đã xác nhận.") },
            confirmButton = {
                TextButton({
                    confirmEnd = false
                    model.end()
                }, enabled = canLeave) { Text("Kết thúc và xem tổng kết") }
            },
            dismissButton = { TextButton({ confirmEnd = false }) { Text("Tiếp tục luyện") } },
        )
    }
    model.supplement?.let { words ->
        val extra = (minOf(5, words.spellings.size) - words.rememberedCount).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = model::dismissSupplement,
            title = { Text("Bổ sung từ để luyện?") },
            text = { Text("Bạn đã ghi nhớ ${words.rememberedCount} từ trong bộ này. Bổ sung $extra từ để bắt đầu.") },
            confirmButton = { TextButton(model::confirmSupplement) { Text("Bổ sung và bắt đầu") } },
            dismissButton = { TextButton(model::dismissSupplement) { Text("Để sau") } },
        )
    }
}

@Composable
private fun ChooseConversation(model: ChatViewModel) {
    val canChoose = !model.busy && !model.waitingForWrite
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        FallenCard(color = Tint) {
            FallenIcon(AppIcon.Chat, tint = Primary)
            Text("Luyện dùng từ trong hội thoại", style = MaterialTheme.typography.headlineSmall)
            Text("Chọn bộ từ và tình huống. Mỗi phiên tối đa 15 lượt.", color = Muted)
        }
        SectionHeading("Bộ từ hệ thống")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            model.decks.forEach { deck ->
                FilterChip(model.deck?.id == deck.id, { model.selectDeck(deck) }, { Text(deck.name) }, enabled = canChoose)
            }
        }
        SectionHeading("Tình huống")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            model.topics.forEach { topic ->
                FilterChip(model.topic?.id == topic.id, { model.selectTopic(topic) }, { Text(topic.name) }, enabled = canChoose)
            }
        }
        model.topic?.let { Text(it.context, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (!model.busy && model.error == null && (model.decks.isEmpty() || model.topics.isEmpty())) {
            EmptyState("Chưa có dữ liệu hội thoại", "Cần một bộ từ và một tình huống để bắt đầu.")
        }
        ActionButton("Bắt đầu hội thoại", Modifier.testTag("chat_start"),
            enabled = canChoose && !model.limitReached && model.deck != null && model.topic != null, onClick = model::prepare)
        OutlineButton("Lịch sử hội thoại", enabled = canChoose, onClick = model::openHistory)
    }
}

@Composable
private fun ColumnScope.Conversation(model: ChatViewModel, session: ChatSession) {
    val listState = rememberLazyListState()
    val pendingMessage = model.pendingMessage
    val lastMessageIndex = 2 * (model.pairs.size + if (pendingMessage == null) 0 else 1)
    LaunchedEffect(model.pairs.size, pendingMessage != null) {
        listState.scrollToItem(lastMessageIndex)
    }
    Text("${model.pairs.size}/15 lượt đã xác nhận", style = MaterialTheme.typography.labelLarge)
    if (session.words.isNotEmpty()) {
        Text(
            session.words.joinToString(" · "),
            Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        if (pendingMessage != null) {
            item(key = "pending-learner") { ChatBubble("Bạn", pendingMessage, true) }
            item(key = "pending-reply") { ChatWaitingReply() }
        }
    }
    if (model.pairs.size >= 15) {
        Text("Đã đủ 15 lượt. Chọn Kết thúc để xem tổng kết.", Modifier.padding(vertical = 12.dp))
    } else if (!model.interrupted) {
        val canSend = !model.busy && model.retry == null
        val colors = MaterialTheme.colorScheme
        val brand = LocalFallenBrandColors.current
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                if (pendingMessage == null) model.draft else "",
                model::type,
                Modifier.weight(1f).testTag("chat_input"),
                label = { Text("Viết câu trả lời") },
                shape = RoundedCornerShape(20.dp),
                maxLines = 3,
                enabled = canSend,
            )
            FilledIconButton(
                onClick = model::send,
                modifier = Modifier.size(48.dp),
                enabled = canSend && model.draft.isNotBlank(),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = brand.action,
                    contentColor = brand.onAction,
                    disabledContainerColor = colors.surfaceVariant,
                    disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f),
                ),
            ) {
                FallenIcon(AppIcon.Send, description = "Gửi")
            }
        }
    }
}

@Composable
private fun ChatWaitingReply() {
    val colors = MaterialTheme.colorScheme
    val motion = rememberInfiniteTransition(label = "Chat waiting")
    Surface(
        modifier = Modifier.testTag("chat_waiting_reply").semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        },
        color = colors.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 4.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Đang chuẩn bị câu trả lời", Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { index ->
                    val opacity by motion.animateFloat(
                        initialValue = 0.38f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            tween(420), RepeatMode.Reverse,
                            StartOffset(index * 150, StartOffsetType.FastForward),
                        ),
                        label = "Waiting dot",
                    )
                    Box(Modifier.size(5.dp).graphicsLayer { alpha = opacity }.background(colors.primary, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(label: String, text: String, learner: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (learner) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(Modifier.fillMaxWidth(0.88f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (learner) 20.dp else 4.dp, bottomEnd = if (learner) 4.dp else 20.dp),
            color = if (learner) colors.primaryContainer else colors.surface) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        item { Text("Nhìn lại lần luyện.", style = MaterialTheme.typography.headlineSmall) }
        if (history != null && history.items.isEmpty()) {
            item { EmptyState("Chưa có phiên hội thoại", "Tổng kết các phiên đã hoàn thành sẽ xuất hiện ở đây.") }
        }
        items(history?.items.orEmpty(), key = { it.id }) { summary ->
            Card(onClick = { model.openSummary(summary.id) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(model.topicName(summary), style = MaterialTheme.typography.titleMedium)
                    Text("${dayLabel(summary.date)} · ${summary.turns} lượt")
                }
            }
        }
        if (history?.cursor != null) item {
            OutlinedButton(model::loadMore, Modifier.fillMaxWidth(), enabled = !model.busy) { Text("Tải thêm tổng kết") }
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
        Text("${summary.turns}/15 lượt · ${summary.mentionedWords} từ đã dùng")
        Text(dayLabel(summary.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (summary.strengths.isNotEmpty()) {
            Text("Điểm tốt", style = MaterialTheme.typography.titleMedium)
            summary.strengths.forEach { Text(it) }
        }
        if (summary.tips.isNotEmpty()) {
            Text("Gợi ý luyện thêm", style = MaterialTheme.typography.titleMedium)
            summary.tips.forEach { Text(it) }
        } else if (summary.feedbackStatus == "UNAVAILABLE") {
            Text("Chưa lấy được gợi ý cho phiên này.")
        } else if (summary.turns == 0) {
            Text("Phiên này chưa có lượt nào được xác nhận.")
        }
        ActionButton("Xem lịch sử tổng kết", onClick = model::openHistory)
    }
}

private fun ChatViewModel.topicName(summary: ChatSummary) =
    topics.firstOrNull { it.id == summary.topicId }?.name ?: "Phiên hội thoại"

private fun dayLabel(value: String): String =
    runCatching { Instant.parse(value).atOffset(ZoneOffset.ofHours(7)).toLocalDate().toString() }
        .getOrDefault(value.take(10))
