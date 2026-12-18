package com.fallen.presentation.features.practice

import androidx.compose.ui.res.stringResource
import com.fallen.R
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
import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameRound
import com.fallen.domain.model.GameResult
import com.fallen.domain.port.GameRepository
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint

@Composable
internal fun GameScreen(games: GameRepository, speech: SpeechPlayer, initialMode: GameMode = GameMode.MATCH_MEANINGS, onBack: () -> Unit) {
    val model: GameViewModel = viewModel(key = initialMode.name) { GameViewModel(games, initialMode) }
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
            if (result == null) {
                Header(model.mode.title, back, trailing = { GameHelp(model.mode) })
                GameSetup(model, speech, canAct, Modifier.weight(1f))
            } else {
                Header("Kết quả", back, trailing = { GameHelp(model.mode) })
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
                TextButton({ confirmEnd = false; speech.stop(); model.end() }) { Text(stringResource(R.string.thoat_va_xem_tong_ket)) }
            },
            dismissButton = { TextButton({ confirmEnd = false }) { Text(stringResource(R.string.tiep_tuc_choi)) } },
        )
    }
}

@Composable
private fun GameSummary(result: GameResult, mode: GameMode, playAgain: () -> Unit, onBack: () -> Unit) {
    val listen = mode == GameMode.LISTEN_AND_TYPE
    val answered = result.correct + result.incorrect
    val noScore = answered == 0
    val color = Primary
    val reduce = LocalStudyPreferences.current.reduceMotion
    val score = remember { Animatable(0f) }
    LaunchedEffect(result, reduce) {
        val target = result.accuracy?.toFloat() ?: 0f
        if (reduce) score.snapTo(target) else score.animateTo(target, tween(850))
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (noScore) {
            FallenIcon(if (listen) AppIcon.Listen else AppIcon.Match, Modifier.size(64.dp), tint = color)
            Text(stringResource(R.string.chua_co_cau_tra_loi), style = MaterialTheme.typography.titleLarge)
        } else {
            Box(Modifier.size(188.dp), contentAlignment = Alignment.Center) {
                val track = Tint
                Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                    val stroke = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(track, style = stroke)
                    drawArc(color, -90f, score.value * 3.6f, false, style = stroke)
                    if (score.value >= 80f) drawCircle(androidx.compose.ui.graphics.Color(0xFFFFBE38), 6.dp.toPx(),
                        androidx.compose.ui.geometry.Offset(center.x, 0f))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FallenIcon(if (listen) AppIcon.Listen else AppIcon.Match, tint = color)
                    Text("${score.value.toInt()}%", style = MaterialTheme.typography.displaySmall, color = color)
                    Text(stringResource(R.string.ty_le_dung), color = Muted)
                }
            }
            Text("${result.correct}/$answered từ đúng", style = MaterialTheme.typography.titleLarge)
        }
        FallenCard(color = Tint) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ResultMetric(result.practiced.toString(), "Từ đã luyện", Modifier.weight(1f))
                if (!noScore) ResultMetric(result.bestStreak.toString(), "Chuỗi đúng", Modifier.weight(1f))
                if (listen && result.unanswered > 0) ResultMetric(result.unanswered.toString(), "Bỏ qua", Modifier.weight(1f))
            }
        }
        ActionButton("Chơi lại", onClick = playAgain)
        TextButton(onClick = onBack) { Text(stringResource(R.string.ve_hom_nay)) }
    }
}

@Composable
internal fun RoundHeader(model: GameViewModel, round: GameRound, enabled: Boolean, back: () -> Unit, pause: () -> Unit) {
    val color = Primary
    Header(model.mode.title, back, trailing = {
        IconButton(onClick = pause, enabled = enabled) {
            Canvas(Modifier.size(22.dp).semantics { contentDescription = "Tạm dừng" }) {
                for (x in listOf(.34f, .66f)) {
                    drawLine(color, center.copy(x = size.width * x, y = size.height * .18f),
                        center.copy(x = size.width * x, y = size.height * .82f), 4.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    })
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(model.deck?.name ?: "Đã lưu", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelLarge)
        Text("Lượt ${round.order}", color = Primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ResultMetric(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
