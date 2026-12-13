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
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*

@Composable
internal fun GameScreen(learning: FirebaseLearningStore, speech: SpeechPlayer, initialMode: GameMode = GameMode.MATCH_MEANINGS, guest: GameRepository? = null, onSurvival: (() -> Unit)? = null, onSurvivalV4: (() -> Unit)? = null, onBack: () -> Unit) {
    val model: GameViewModel = viewModel(key = initialMode.name) { GameViewModel(guest ?: GameStore(learning), initialMode) }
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
    } else if (session != null && result == null) {
        MatchGameRound(model, session.round, canAct, back) { confirmEnd = true }
    } else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            val title = when {
                result == null -> "Trò chơi ôn từ"
                model.mode == GameMode.LISTEN_AND_TYPE -> "Tổng kết nghe điền từ"
                else -> "Tổng kết nối nghĩa"
            }
            Header(title, back)
            if (result == null) {
                GameSetup(model, speech, canAct, Modifier.weight(1f), onSurvival, onSurvivalV4)
            } else {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.error != null || model.retry != null) {
                        ErrorText(model.error ?: "Chưa hoàn tất lượt chơi.", model.retry)
                    }
                    GameSummary(result, model.mode, model::playAgain, close)
                }
            }
        }
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text(if (model.mode == GameMode.LISTEN_AND_TYPE && !model.roundSaved) "Tạm dừng lượt chơi" else "Dừng trò chơi?") },
            text = {
                Text(when {
                    model.roundSaved -> "Xem tổng kết các lượt đã lưu."
                    model.mode == GameMode.MATCH_MEANINGS -> "Lưu các câu đã trả lời trong lượt này."
                    else -> "Thoát sẽ bỏ kết quả tạm của từ đang làm. Các lượt đã lưu vẫn được giữ."
                })
            },
            confirmButton = {
                TextButton({ confirmEnd = false; speech.stop(); model.end() }) { Text("Thoát và xem tổng kết") }
            },
            dismissButton = { TextButton({ confirmEnd = false }) { Text("Tiếp tục chơi") } },
        )
    }
}

@Composable
private fun GameSummary(result: GameResult, mode: GameMode, playAgain: () -> Unit, onBack: () -> Unit) {
    val listen = mode == GameMode.LISTEN_AND_TYPE
    val answered = result.correct + result.incorrect
    val noScore = answered == 0
    FallenCard(color = Tint) {
        var showRules by rememberSaveable { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (noScore) "Chưa có câu trả lời" else "Kết quả lượt chơi",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = Ink,
            )
            IconButton(onClick = { showRules = true }) {
                FallenIcon(AppIcon.Info, Modifier.size(22.dp), description = "Cách tính điểm", tint = Primary)
            }
        }
        if (showRules) {
            AlertDialog(
                onDismissRequest = { showRules = false },
                title = { Text("Cách tính điểm") },
                text = {
                    Text(
                        if (listen) "Từ bỏ qua không tính vào tỷ lệ đúng."
                        else "Mỗi từ chỉ tính lần ghép đầu tiên."
                    )
                },
                confirmButton = { TextButton(onClick = { showRules = false }) { Text("Đóng") } },
            )
        }
        if (!noScore) {
            Text("${result.correct} / $answered", style = MaterialTheme.typography.displayMedium, color = Primary)
            Text("Đúng ngay lần đầu", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ResultMetric(result.accuracy?.let { "$it%" } ?: "Chưa có dữ liệu", "Tỷ lệ đúng", Modifier.weight(1f))
        ResultMetric(result.bestStreak.toString(), "Chuỗi đúng cao nhất", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ResultMetric(result.practiced.toString(), "Từ đã luyện", Modifier.weight(1f))
        if (listen) ResultMetric(result.unanswered.toString(), "Từ bỏ qua", Modifier.weight(1f))
    }
    ActionButton("Chơi lại", onClick = playAgain)
    OutlineButton("Về Hôm nay", onClick = onBack)
}

@Composable
private fun ResultMetric(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
