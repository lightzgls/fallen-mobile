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
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.*

@Composable
internal fun GameScreen(learning: FirebaseLearningStore, speech: SpeechPlayer, initialMode: GameMode = GameMode.MATCH_MEANINGS, guest: GameRepository? = null, onBack: () -> Unit) {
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
            Header(
                    when {
                        result != null -> if (model.mode == GameMode.LISTEN_AND_TYPE) "Tổng kết nghe điền từ" else "Tổng kết nối nghĩa"
                        model.mode == GameMode.LISTEN_AND_TYPE -> "Chuẩn bị nghe"
                        else -> "Trò chơi ôn từ"
                    },
                    back,
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            model.retry?.let { retry -> OutlinedButton(retry) { Text("Thử lại") } }
            if (result != null) GameSummary(result, model.mode, model::playAgain, close)
            else ChooseGame(model, speech, canAct)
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
private fun ChooseGame(model: GameViewModel, speech: SpeechPlayer, canAct: Boolean) {
    val defaultBritish = LocalStudyPreferences.current.britishAccent
    var british by rememberSaveable(defaultBritish) { mutableStateOf(defaultBritish) }
    var systemSource by rememberSaveable { mutableStateOf(model.deck != null || model.decks.isNotEmpty()) }
    val listen = model.mode == GameMode.LISTEN_AND_TYPE
    val noPlayableAudio = listen && model.eligible == 0 && (!systemSource || model.deck != null)
    val selectSystemSource = {
        systemSource = true
        model.decks.firstOrNull()?.let { model.selectSource(model.mode, it) }
        Unit
    }
    FallenCard(color = Tint) {
        FallenIcon(if (listen) AppIcon.Listen else AppIcon.Match)
        Text(if (listen) "Nghe và viết lại một từ" else "Ghép từ với nghĩa", style = MaterialTheme.typography.headlineSmall)
        Text(if (listen) "Nghe phát âm, dùng nghĩa làm gợi ý, rồi nhập câu trả lời." else "Chọn từ tiếng Anh, rồi chọn nghĩa tương ứng. Mỗi lượt có 5 cặp.", color = Muted)
    }
    SectionHeading("Cách luyện")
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
    SectionHeading("Nguồn từ")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(systemSource, selectSystemSource, { Text("Bộ hệ thống") }, enabled = canAct)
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
    model.eligible?.takeIf { !noPlayableAudio && (!systemSource || model.deck != null) }?.let {
        Text(
            if (model.ready) "$it từ phù hợp" else "Nguồn này chưa đủ từ phù hợp ($it từ).",
            color = if (model.ready) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
    if (noPlayableAudio) {
        Text("Chọn nguồn khác nhé.", style = MaterialTheme.typography.titleMedium)
        Text("Nguồn này chưa có từ kèm âm thanh hợp lệ để chơi Nghe điền từ.")
        if (!systemSource && canAct && model.decks.isNotEmpty()) {
            OutlineButton("Chọn bộ từ hệ thống", onClick = selectSystemSource)
        }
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
private fun GameSummary(result: GameResult, mode: GameMode, playAgain: () -> Unit, onBack: () -> Unit) {
    val listen = mode == GameMode.LISTEN_AND_TYPE
    val answered = result.correct + result.incorrect
    val noScore = answered == 0
    Text("${mode.title.uppercase()} · PHIÊN ĐÃ KẾT THÚC", style = MaterialTheme.typography.labelLarge)
    Text(if (noScore) "Bạn đã kết thúc phiên." else "Thêm một lần luyện.", style = MaterialTheme.typography.headlineSmall)
    Text("${result.correct} / $answered", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
    Text("Đúng lần đầu / đã trả lời", style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ResultMetric(result.accuracy?.let { "$it%" } ?: "Chưa có dữ liệu", "Tỷ lệ đúng", Modifier.weight(1f))
        ResultMetric(result.bestStreak.toString(), "Chuỗi đúng cao nhất", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ResultMetric(result.practiced.toString(), "Từ đã luyện", Modifier.weight(1f))
        if (listen) ResultMetric(result.unanswered.toString(), "Từ bỏ qua", Modifier.weight(1f))
    }
    Text(
        when {
            noScore -> "Phiên này chưa có câu trả lời nào được chấm."
            listen -> "Từ bỏ qua không nằm trong tỷ lệ đúng."
            else -> "Kết quả tính theo lần ghép đầu tiên của mỗi từ."
        },
        style = MaterialTheme.typography.bodySmall,
    )
    ActionButton(if (noScore) "Bắt đầu phiên mới" else "Chơi lại · phiên mới", onClick = playAgain)
    OutlineButton("Về Hôm nay", onClick = onBack)
}

@Composable
private fun ResultMetric(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GameButton(label: String, enabled: Boolean, action: () -> Unit) {
    ActionButton(label, enabled = enabled, onClick = action)
}
