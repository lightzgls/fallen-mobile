package com.fallen.presentation.features.games

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.port.SpeechPlayer

@Composable
internal fun GameScreen(learning: FirebaseLearningStore, speech: SpeechPlayer, initialMode: GameMode = GameMode.MATCH_MEANINGS, onBack: () -> Unit) {
    val model: GameViewModel = viewModel(key = initialMode.name) { GameViewModel(GameStore(learning), initialMode) }
    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    val session = model.game
    val result = model.result
    val canAct = !model.busy && model.retry == null
    val close = {
        speech.stop()
        if (result != null) model.playAgain()
        onBack()
    }
    val back: () -> Unit = {
        if (!model.waitingForWrite) {
            if (session == null || result != null) close() else confirmEnd = true
        }
    }
    BackHandler(onBack = back)
    if (session != null && result == null && model.mode == GameMode.LISTEN_AND_TYPE) {
        ListenGameRound(model, session.round, speech, canAct, back) { confirmEnd = true }
    } else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(back, enabled = !model.waitingForWrite) { Text("‹ Quay lại") }
                Text(
                    when {
                        result != null -> "Tổng kết"
                        session != null -> model.mode.title
                        model.mode == GameMode.LISTEN_AND_TYPE -> "Chuẩn bị nghe"
                        else -> "Trò chơi ôn từ"
                    },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (session != null && result == null) {
                    TextButton({ confirmEnd = true }, enabled = canAct) { Text("Dừng") }
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            model.retry?.let { retry -> OutlinedButton(retry) { Text("Thử lại") } }
            when {
                result != null -> GameSummary(result, model::playAgain, close)
                session == null -> ChooseGame(model, speech, canAct)
                model.roundSaved -> {
                    Text("Kết quả lượt ${session.round.order}", style = MaterialTheme.typography.titleLarge)
                    session.round.questions.forEach { question ->
                        val status = when (question.firstResult) {
                            "CORRECT" -> "Đúng lần đầu"
                            "INCORRECT" -> "Sai lần đầu"
                            else -> "Chưa trả lời"
                        }
                        Text("${question.spelling} · $status")
                    }
                    Text("Kỷ lục chuỗi đúng: ${session.bestStreak}")
                    GameButton("Chơi lượt tiếp", canAct, model::next)
                    OutlinedButton(model::end, enabled = canAct) { Text("Xem tổng kết") }
                }
                else -> MatchRound(model, session.round, canAct)
            }
        }
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("Dừng trò chơi?") },
            text = {
                Text(when {
                    model.roundSaved -> "Xem tổng kết các lượt đã lưu."
                    model.mode == GameMode.MATCH_MEANINGS -> "Lưu các câu đã trả lời trong lượt này."
                    else -> "Hủy lượt nghe đang mở và giữ kết quả các lượt đã lưu."
                })
            },
            confirmButton = {
                TextButton({ confirmEnd = false; speech.stop(); model.end() }) { Text("Dừng và xem kết quả") }
            },
            dismissButton = { TextButton({ confirmEnd = false }) { Text("Tiếp tục chơi") } },
        )
    }
}

@Composable
private fun ChooseGame(model: GameViewModel, speech: SpeechPlayer, canAct: Boolean) {
    var british by rememberSaveable { mutableStateOf(false) }
    var systemSource by rememberSaveable { mutableStateOf(model.deck != null || model.decks.isNotEmpty()) }
    val listen = model.mode == GameMode.LISTEN_AND_TYPE
    Text(if (listen) "Nghe và viết lại một từ." else "Đổi cách ôn một chút.", style = MaterialTheme.typography.headlineSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GameMode.entries.forEach { mode ->
            FilterChip(
                selected = model.mode == mode,
                onClick = { model.selectSource(mode, model.deck) },
                label = { Text(mode.title) },
                enabled = canAct,
            )
        }
    }
    Text("NGUỒN TỪ", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(systemSource, {
            systemSource = true
            model.decks.firstOrNull()?.let { model.selectSource(model.mode, it) }
        }, { Text("Bộ hệ thống") }, enabled = canAct)
        FilterChip(!systemSource, {
            systemSource = false
            model.selectSource(model.mode, null)
        }, { Text("Kho cá nhân") }, enabled = canAct)
    }
    if (systemSource) {
        Text("Bộ từ đang chọn", style = MaterialTheme.typography.bodySmall)
        model.decks.forEach { deck ->
            FilterChip(model.deck?.id == deck.id, { model.selectSource(model.mode, deck) },
                { Text(deck.name) }, enabled = canAct)
        }
        if (!model.busy && model.decks.isEmpty()) Text("Chưa có bộ từ hệ thống được công bố.")
    }
    model.eligible?.takeIf { !systemSource || model.deck != null }?.let {
        Text(
            if (model.ready) "$it từ phù hợp" else "Nguồn này chưa đủ từ phù hợp ($it từ).",
            color = if (model.ready) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
    if (listen) {
        Text("GIỌNG ĐỌC", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(british, { british = true }, { Text("Anh–Anh") }, enabled = canAct)
            FilterChip(!british, { british = false }, { Text("Anh–Mỹ") }, enabled = canAct)
        }
    }
    Text(
        if (listen) "Mỗi lượt một từ. Nghĩa và từ loại hiện ngay từ đầu."
        else "Mỗi lượt có 5 cặp. Kết quả tính theo lần ghép đầu.",
        style = MaterialTheme.typography.bodyMedium,
    )
    GameButton(if (listen) "Bắt đầu nghe điền từ" else "Bắt đầu nối nghĩa",
        canAct && model.ready && (!systemSource || model.deck != null)) {
        val voice = if (listen) speech.configuration(british, false) else null
        model.start(voice)
    }
}

@Composable
private fun MatchRound(model: GameViewModel, round: GameRound, canAct: Boolean) {
    Text("Chọn từ, rồi chọn nghĩa.", style = MaterialTheme.typography.headlineSmall)
    Text("${model.matched.size}/${round.questions.size} cặp")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            round.questions.forEach { question ->
                MatchChoice(
                    question.spelling, model.selected?.id == question.id, question.id in model.matched, canAct,
                ) { model.selectWord(question) }
            }
        }
        Column(Modifier.weight(1f)) {
            model.meaningOrder.forEach { question ->
                MatchChoice(question.meaning, false, question.id in model.matched, canAct && model.selected != null) {
                    model.selectMeaning(question)
                }
            }
        }
    }
    if (model.wrong) Text("Cặp này chưa đúng. Hãy chọn lại.", color = MaterialTheme.colorScheme.error)
    if (model.matched.size == round.questions.size) {
        GameButton("Xem kết quả lượt", canAct, model::completeMatch)
    }
}

@Composable
private fun MatchChoice(label: String, selected: Boolean, matched: Boolean, enabled: Boolean, action: () -> Unit) {
    FilterChip(
        selected = selected || matched,
        onClick = action,
        label = { Text(if (matched) "✓ $label" else label) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled && !matched,
    )
}

@Composable
private fun GameSummary(result: GameResult, playAgain: () -> Unit, onBack: () -> Unit) {
    Text("Thêm một lần luyện.", style = MaterialTheme.typography.headlineSmall)
    Text("${result.correct} đúng · ${result.incorrect} sai · ${result.unanswered} chưa trả lời")
    Text("Độ chính xác: ${result.accuracy?.let { "$it%" } ?: "—"}")
    Text("Kỷ lục chuỗi đúng: ${result.bestStreak}")
    GameButton("Chơi lại", true, playAgain)
    OutlinedButton(onBack) { Text("Về Hôm nay") }
}

@Composable
private fun GameButton(label: String, enabled: Boolean, action: () -> Unit) {
    Button(action, Modifier.fillMaxWidth(), enabled = enabled) { Text(label) }
}
