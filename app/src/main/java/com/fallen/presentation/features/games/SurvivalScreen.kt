package com.fallen.presentation.features.games

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.SectionHeading

@Composable
internal fun SurvivalScreen(learning: FirebaseLearningStore, onBack: () -> Unit) {
    val model: SurvivalViewModel = viewModel { SurvivalViewModel(SurvivalStore(learning)) }
    val game = model.game
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    val back: () -> Unit = {
        if (!model.busy && !model.pendingWrite) {
            if (game?.status == SurvivalStatus.ACTIVE) confirmStop = true else {
                model.reset()
                onBack()
            }
        }
    }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Header("Sinh tồn từ vựng", back)
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            model.error?.let { ErrorText(it, model.retry) }
            when {
                game == null -> SurvivalSetup(model)
                game.status == SurvivalStatus.ACTIVE || model.feedback != null ->
                    SurvivalBattle(game, model.answered?.question ?: game.question, model)
                else -> SurvivalResult(game, model::reset, back)
            }
        }
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Dừng ải này?") },
            text = { Text("Bạn sẽ xem kết quả các câu đã trả lời.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    model.stop()
                }) { Text("Dừng và xem kết quả") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Chơi tiếp") } },
        )
    }
}

@Composable
private fun SurvivalSetup(model: SurvivalViewModel) {
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    FallenCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Text("Khu rừng từ vựng", style = MaterialTheme.typography.headlineSmall)
        Text("Bắt đầu với 3 tim. Vượt qua hai vòng để gặp Boss.")
    }
    SectionHeading("Nguồn từ")
    OutlineButton(
        model.deck?.name ?: "Kho cá nhân", enabled = !model.busy && !model.pendingWrite,
        onClick = { choosingSource = true },
    )
    model.eligibility?.let {
        Text(
            if (model.ready) "${it.count} từ phù hợp" else "Có ${it.count} từ phù hợp, cần ít nhất ${it.required}.",
            color = if (model.ready) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
    ActionButton("Vào ải", enabled = model.ready && !model.busy && model.retry == null, onClick = model::start)
    if (choosingSource) {
        GameSourceDialog(model.decks, model.deck, { choosingSource = false }) { selected ->
            choosingSource = false
            model.selectSource(selected)
        }
    }
}

@Composable
private fun SurvivalBattle(game: SurvivalSession, question: SurvivalQuestion?, model: SurvivalViewModel) {
    if (question == null) return
    val shownRound = model.answered?.round ?: game.round
    val feedback = model.feedback
    val colors = MaterialTheme.colorScheme
    FallenCard(color = colors.primaryContainer) {
        Text(if (shownRound == 3) "Boss Rồng Rêu" else "Vòng $shownRound / 3", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${game.health} / 3 tim")
            Text("${game.xp} XP")
        }
        if (shownRound == 3) Text("${game.enemyHealth} / 80 HP", style = MaterialTheme.typography.bodyMedium)
        Text("${game.correct} / 12 câu đúng · Combo ${game.streak}", style = MaterialTheme.typography.bodyMedium)
    }
    Text(
        if (question.direction == "MEANING") "Chọn nghĩa tiếng Việt" else "Chọn từ tiếng Anh",
        style = MaterialTheme.typography.titleMedium,
    )
    Text(question.prompt, Modifier.testTag("survival_prompt"), style = MaterialTheme.typography.headlineSmall)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        question.options.forEachIndexed { index, option ->
            val color = when {
                feedback?.correctIndex == index -> colors.tertiaryContainer
                feedback?.selected == index -> colors.errorContainer
                else -> colors.surface
            }
            Surface(
                onClick = { model.answer(index) },
                enabled = feedback == null && !model.busy && model.retry == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("survival_choice_$index"),
                shape = MaterialTheme.shapes.medium,
                color = color,
            ) {
                Text(option, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    if (feedback != null) {
        Text(
            when {
                feedback.healed -> "Đúng rồi. Hồi 1 tim khi vào Boss."
                feedback.correct -> "Đúng rồi."
                else -> "Đáp án đúng là ${feedback.answer}."
            },
            color = if (feedback.correct) colors.onSurface else colors.error,
        )
        ActionButton(
            if (game.status == SurvivalStatus.ACTIVE) "Tiếp tục" else "Xem kết quả",
            enabled = !model.busy, onClick = model::advance,
        )
    }
}

@Composable
private fun SurvivalResult(game: SurvivalSession, restart: () -> Unit, onBack: () -> Unit) {
    FallenCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            when (game.status) {
                SurvivalStatus.WON -> "Đã hạ Boss Rồng Rêu"
                SurvivalStatus.LOST -> "Đã hết tim"
                else -> "Đã dừng ải"
            },
            style = MaterialTheme.typography.headlineSmall,
        )
        Text("${game.correct} / ${game.correct + game.incorrect} câu đúng · ${game.xp} XP")
        Text("${game.practiced} từ đã luyện · Combo cao nhất ${game.bestStreak}")
    }
    if (game.missed.isNotEmpty()) {
        SectionHeading("Từ cần luyện lại")
        game.missed.forEach {
            FallenCard {
                Text(it.spelling, style = MaterialTheme.typography.titleMedium)
                Text(it.meaning)
            }
        }
    }
    ActionButton("Chọn nguồn từ", onClick = restart)
    OutlineButton("Về trò chơi", onClick = onBack)
}
