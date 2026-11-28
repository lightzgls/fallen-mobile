package com.fallen.presentation.features.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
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
    val instructionIcon = when (question.challenge) {
        SurvivalChallenge.BLANK -> AppIcon.Flip
        SurvivalChallenge.LISTEN -> AppIcon.Listen
        SurvivalChallenge.SPELLING -> AppIcon.Decks
        SurvivalChallenge.SYNONYM -> AppIcon.Match
        null -> AppIcon.Library
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FallenIcon(instructionIcon, Modifier.size(18.dp), tint = colors.primary)
        Text(instruction, Modifier.testTag("survival_instruction"), color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }
    if (question.challenge == SurvivalChallenge.LISTEN) {
        ListeningPrompt(question, roundKey, enabled, speech)
    } else {
        Text(question.prompt, Modifier.testTag("survival_prompt"), style = MaterialTheme.typography.headlineSmall)
        question.clue?.let {
            Text(it, Modifier.testTag("survival_clue"), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (question.challenge == SurvivalChallenge.SPELLING) {
        SpellingTiles(question.letters, roundKey, enabled, feedback?.correct, spell)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 275.dp) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.options.chunked(columns).forEachIndexed { row, options ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEachIndexed { column, option ->
                        val index = row * columns + column
                        val state = when (index) {
                            feedback?.correctIndex -> AnswerCardState.CORRECT
                            feedback?.selected -> AnswerCardState.WRONG
                            selected -> AnswerCardState.SELECTED
                            else -> if (enabled) AnswerCardState.READY else AnswerCardState.DISABLED
                        }
                        AnswerCommandCard(option, index, state, enabled, Modifier.weight(1f)) {
                            if (question.challenge == SurvivalChallenge.LISTEN) speech.stop()
                            select(index)
                        }
                    }
                }
            }
        }
    }
}

private enum class AnswerCardState(val announcement: String?) {
    READY(null), SELECTED("Đang chọn"), CORRECT("Đáp án đúng"), WRONG("Đáp án sai"), DISABLED(null),
}

@Composable
private fun AnswerCommandCard(
    answer: String,
    index: Int,
    state: AnswerCardState,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val pressScale by animateFloatAsState(if (pressed && !reduceMotion) .975f else 1f, tween(110), label = "command press")
    val fill = when (state) {
        AnswerCardState.CORRECT -> colors.tertiaryContainer
        AnswerCardState.WRONG -> colors.errorContainer
        AnswerCardState.SELECTED -> colors.primaryContainer
        AnswerCardState.READY -> colors.surfaceContainerHigh
        AnswerCardState.DISABLED -> colors.surfaceContainerLow
    }
    val ink = when (state) {
        AnswerCardState.CORRECT -> colors.onTertiaryContainer
        AnswerCardState.WRONG -> colors.onErrorContainer
        AnswerCardState.SELECTED -> colors.onPrimaryContainer
        AnswerCardState.DISABLED -> colors.onSurfaceVariant
        AnswerCardState.READY -> colors.onSurface
    }
    val edge = when {
        state == AnswerCardState.CORRECT || state == AnswerCardState.WRONG -> ink
        pressed || state == AnswerCardState.SELECTED -> colors.primary
        else -> colors.outlineVariant
    }
    Surface(
        onClick = onClick, enabled = enabled, interactionSource = interactions,
        modifier = modifier.fillMaxHeight().heightIn(min = 59.dp).testTag("survival_choice_$index")
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics { state.announcement?.let { stateDescription = it } },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (pressed || state.announcement != null) 2.dp else 1.dp, edge),
        color = fill, contentColor = ink,
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            when (state) {
                AnswerCardState.CORRECT -> FallenIcon(AppIcon.Check, Modifier.size(17.dp))
                AnswerCardState.WRONG -> FallenIcon(AppIcon.Close, Modifier.size(17.dp))
                else -> Box(Modifier.padding(4.dp).size(8.dp).rotate(45f).border(1.5.dp, edge))
            }
            Text(answer, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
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
private fun SpellingTiles(letters: List<String>, roundKey: String, enabled: Boolean, correct: Boolean?, spell: (String) -> Unit) {
    var picked by remember(roundKey) { mutableStateOf<List<Int>>(emptyList()) }
    val assembled = picked.joinToString("") { letters[it] }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            assembled.uppercase().ifEmpty { "_ ".repeat(letters.size).trimEnd() },
            Modifier.weight(1f).testTag("survival_spelled").semantics {
                if (correct != null) stateDescription = if (correct) "Đáp án đúng" else "Đáp án sai"
            },
            color = when (correct) {
                true -> MaterialTheme.colorScheme.primary
                false -> MaterialTheme.colorScheme.error
                null -> MaterialTheme.colorScheme.onSurface
            },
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
