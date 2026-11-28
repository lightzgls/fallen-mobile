package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.OutlineButton

@Composable
internal fun SurvivalQuestionInput(
    question: SurvivalQuestion,
    roundKey: String,
    feedback: SurvivalFeedback?,
    selected: Int?,
    enabled: Boolean,
    speech: SpeechPlayer,
    select: (Int) -> Unit,
    spell: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val instruction = when (question.challenge) {
        SurvivalChallenge.BLANK -> "Điền từ vào câu"
        SurvivalChallenge.LISTEN -> "Nghe và chọn từ"
        SurvivalChallenge.SPELLING -> "Ghép chữ thành từ"
        SurvivalChallenge.SYNONYM -> "Chọn từ đồng nghĩa"
        null -> if (question.direction == "MEANING") "Chọn nghĩa tiếng Việt" else "Chọn từ tiếng Anh"
    }
    Text(instruction, Modifier.testTag("survival_instruction"), color = colors.primary, style = MaterialTheme.typography.labelLarge)
    if (question.challenge == SurvivalChallenge.LISTEN) {
        ListeningPrompt(question, roundKey, enabled, speech)
    } else {
        Text(question.prompt, Modifier.testTag("survival_prompt"), style = MaterialTheme.typography.headlineSmall)
        question.clue?.let {
            Text(it, Modifier.testTag("survival_clue"), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (question.challenge == SurvivalChallenge.SPELLING) {
        SpellingTiles(question.letters, roundKey, enabled, spell)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        question.options.chunked(2).forEachIndexed { row, options ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { column, option ->
                    val index = row * 2 + column
                    val color = when (index) {
                        feedback?.correctIndex -> colors.tertiaryContainer
                        feedback?.selected -> colors.errorContainer
                        selected -> colors.primaryContainer
                        else -> colors.surfaceContainerLow
                    }
                    val ink = when (index) {
                        feedback?.correctIndex -> colors.onTertiaryContainer
                        feedback?.selected -> colors.onErrorContainer
                        selected -> colors.onPrimaryContainer
                        else -> colors.onSurface
                    }
                    Surface(
                        onClick = {
                            if (question.challenge == SurvivalChallenge.LISTEN) speech.stop()
                            select(index)
                        },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 54.dp).testTag("survival_choice_$index"),
                        shape = MaterialTheme.shapes.medium,
                        border = if (index == selected && feedback == null) BorderStroke(2.dp, colors.primary)
                            else BorderStroke(1.dp, colors.outlineVariant),
                        color = color,
                        contentColor = ink,
                    ) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text(option, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningPrompt(question: SurvivalQuestion, roundKey: String, enabled: Boolean, speech: SpeechPlayer) {
    val text = question.audioText ?: return
    var unavailable by remember(roundKey) { mutableStateOf(false) }
    DisposableEffect(roundKey, speech) { onDispose { speech.stop() } }
    OutlineButton("Nghe từ", enabled = enabled) {
        val voice = speech.configuration(false, false) ?: speech.configuration(true, false)
        if (voice == null) unavailable = true
        else speech.speak(Word(question.id, 1, text), voice.locale == "en-GB") { unavailable = true }
    }
    if (unavailable) {
        Text("Không phát được âm thanh. Từ để chọn là $text.")
    }
}

@Composable
private fun SpellingTiles(letters: List<String>, roundKey: String, enabled: Boolean, spell: (String) -> Unit) {
    var picked by remember(roundKey) { mutableStateOf<List<Int>>(emptyList()) }
    val assembled = picked.joinToString("") { letters[it] }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            assembled.uppercase().ifEmpty { "_ ".repeat(letters.size).trimEnd() },
            Modifier.weight(1f).testTag("survival_spelled"),
            style = MaterialTheme.typography.titleLarge,
        )
        TextButton({ picked = picked.dropLast(1) }, enabled = enabled && picked.isNotEmpty()) { Text("Xóa chữ") }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        letters.forEachIndexed { index, letter ->
            val available = index !in picked
            Surface(
                onClick = { picked = picked + index },
                enabled = enabled && available,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("survival_letter_$index"),
                shape = MaterialTheme.shapes.small,
                color = if (available) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(if (available) letter.uppercase() else "·", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (enabled) ActionButton("Ra đòn", enabled = picked.size == letters.size) { spell(assembled) }
}
