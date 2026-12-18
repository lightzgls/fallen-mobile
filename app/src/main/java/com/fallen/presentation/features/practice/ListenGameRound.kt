package com.fallen.presentation.features.practice

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*
import com.fallen.domain.model.GameRound
import com.fallen.domain.model.partOfSpeechLabel
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Green
import com.fallen.presentation.theme.SuccessSurface
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.Radius

@Composable
internal fun ListenGameRound(
    model: GameViewModel,
    round: GameRound,
    speech: SpeechPlayer,
    canAct: Boolean,
    onBack: () -> Unit,
    onStop: () -> Unit,
) {
    val question = round.questions.single()
    val maxLength = remember(question.id, question.spelling, question.alternatives) {
        listenAnswerMaxLength(question)
    }
    val voice = model.playback
    val focus = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalStudyPreferences.current.haptics
    val inputFocus = remember(round.id) { FocusRequester() }
    var input by remember(round.id) { mutableStateOf(TextFieldValue(model.answer.take(maxLength))) }
    var overflowWarning by remember(round.id) { mutableStateOf(false) }
    var missingAnswer by remember(round.id) { mutableStateOf(false) }
    var audioError by remember(round.id) { mutableStateOf<String?>(null) }
    val saved = model.roundSaved
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    LaunchedEffect(saved) {
        if (saved) {
            focus.clearFocus()
            overflowWarning = false
        }
    }

    fun play(slow: Boolean) {
        val config = voice ?: return
        audioError = null
        speech.speak(Word(question.id, 1, question.spelling), config.locale == "en-GB", slow) { audioError = it }
    }

    fun check() {
        if (!canAct || saved) return
        if (model.answer.isBlank()) {
            missingAnswer = true
            inputFocus.requestFocus()
            return
        }
        if (model.wrong) {
            input = input.copy(selection = TextRange(0, input.text.length))
            overflowWarning = false
            inputFocus.requestFocus()
        } else {
            overflowWarning = false
            model.checkAnswer()
        }
    }

    val speaking by speech.speaking.collectAsState()
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(saved, round.id) {
        if (saved && !model.roundSkipped && hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        RoundHeader(model, round, canAct, { speech.stop(); onBack() }, { speech.stop(); onStop() })
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                Box(Modifier.width(if (keyboard) 84.dp else 208.dp)) {
                    PracticeIllustration(true, emptyList(), "", speaking, voice != null && canAct, { play(false) }, false)
                }
                if (keyboard) TextButton({ play(true) }, enabled = voice != null && canAct) { Text(stringResource(R.string.nghe_cham)) }
            }
            if (!keyboard) TextButton({ play(true) }, enabled = voice != null && canAct) {
                FallenIcon(AppIcon.Audio, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.nghe_cham))
            }
            Text(question.meaning, color = Ink, style = typography.headlineSmall, textAlign = TextAlign.Center)
            if (question.partOfSpeech.isNotBlank() && !keyboard) {
                Text(partOfSpeechLabel(question.partOfSpeech), color = Muted, style = typography.bodySmall)
            }
            audioError?.let { Text(it, color = colors.error, style = typography.bodySmall) }
            Surface(Modifier.fillMaxWidth(), shape = Radius, color = White, border = BorderStroke(1.dp, Rule)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    key(round.id) {
                        ListenAnswer(
                            value = if (saved) TextFieldValue(question.spelling) else input,
                            length = if (saved) question.spelling.length else maxLength,
                            reveal = saved,
                            correct = saved && !model.roundSkipped,
                            enabled = canAct && !saved,
                            wrong = model.wrong && !saved,
                            modifier = Modifier.focusRequester(inputFocus),
                            onCheck = ::check,
                            enforceMaxLength = true,
                            overflowWarning = overflowWarning && !saved,
                            hintPrefix = question.spelling.take(model.hintLevel),
                        ) { value ->
                            val raw = value.text
                            if (raw.isNotBlank()) missingAnswer = false
                            if (raw.length > maxLength) {
                                val nextText = if (input.text.length == maxLength && raw.length == maxLength + 1) {
                                    input.text
                                } else {
                                    raw.take(maxLength)
                                }
                                val cursor = if (nextText == input.text) {
                                    input.selection.end.coerceIn(0, nextText.length)
                                } else {
                                    value.selection.end.coerceIn(0, nextText.length)
                                }
                                input = TextFieldValue(nextText, TextRange(cursor))
                                if (nextText != model.answer) model.type(nextText, maxLength)
                                if (!overflowWarning && hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                }
                                overflowWarning = true
                            } else {
                                input = value
                                if (raw != model.answer) model.type(raw, maxLength)
                                if (raw.length < maxLength) overflowWarning = false
                            }
                        }
                    }
                    if (overflowWarning && !saved) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.errorContainer, MaterialTheme.shapes.small)
                                .border(1.dp, colors.error.copy(alpha = 0.35f), MaterialTheme.shapes.small)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .testTag("listen_overflow_warning"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FallenIcon(AppIcon.Warning, Modifier.size(16.dp), tint = colors.error)
                            Text(
                                text = "Đã đạt tối đa $maxLength chữ cái, không thể nhập thêm.",
                                color = colors.onErrorContainer,
                                style = typography.labelMedium,
                            )
                        }
                    }
                    if (saved) {
                        val examples by produceState(question.examples, round.id) {
                            value = model.examples(question)
                        }
                        examples.firstOrNull()?.let { ExamplePassage(it.text, it.translation) }
                    } else {
                        TextButton(
                            onClick = model::hint,
                            modifier = Modifier.align(Alignment.End),
                            enabled = canAct && model.canHint,
                        ) {
                            Text(stringResource(R.string.goi_y))
                        }
                    }
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.error?.let { Text(it, color = colors.error, style = typography.bodyMedium) }
            model.retry?.let { retry -> TextButton(retry) { Text(stringResource(R.string.thu_lai)) } }
        }
        Surface(
            Modifier.fillMaxWidth(), color = White, shadowElevation = 2.dp,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                if (missingAnswer && !saved) {
                    Text(
                        stringResource(R.string.hay_nhap_dap_an),
                        modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = colors.error,
                        style = typography.bodyMedium,
                    )
                }
                ActionButton(
                    if (saved) "Tiếp tục" else if (model.wrong) "Thử lại" else "Kiểm tra",
                    enabled = canAct,
                ) { if (saved) { speech.stop(); model.next() } else check() }
                TextButton(
                    onClick = { focus.clearFocus(); speech.stop(); if (saved) model.end() else model.skip() },
                    modifier = Modifier.fillMaxWidth(), enabled = canAct,
                ) {
                    Text(if (saved) "Kết thúc" else "Bỏ qua", color = Primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListenAnswer(
    value: TextFieldValue,
    length: Int,
    enabled: Boolean,
    wrong: Boolean,
    modifier: Modifier,
    onCheck: () -> Unit,
    enforceMaxLength: Boolean = false,
    reveal: Boolean = false,
    correct: Boolean = false,
    overflowWarning: Boolean = false,
    hintPrefix: String = "",
    onChange: (TextFieldValue) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val slotCount = if (enforceMaxLength) {
        length.coerceAtLeast(1)
    } else {
        maxOf(length, value.text.length, if (focused && value.selection.end == value.text.length) value.text.length + 1 else 0)
    }
    val reduced = LocalStudyPreferences.current.reduceMotion
    var lit by remember(reveal, reduced) { mutableIntStateOf(if (reduced && reveal) slotCount else 0) }
    LaunchedEffect(reveal, reduced) {
        if (reveal && !reduced) repeat(slotCount) {
            lit = it + 1
            delay(320L / slotCount)
        }
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().testTag("game_answer").onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onCheck() }),
        decorationBox = { inner ->
            Box {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slotCount) { index ->
                        val litSlot = reveal && index < lit
                        val active = enabled && focused && index == value.selection.end
                        val isOverflowSlot = enforceMaxLength && overflowWarning && !wrong && index == slotCount - 1
                        val requester = remember { BringIntoViewRequester() }
                        LaunchedEffect(active, isOverflowSlot) { if (active || isOverflowSlot) requester.bringIntoView() }
                        val fill = when {
                            litSlot -> if (correct) SuccessSurface else Tint
                            wrong || isOverflowSlot -> colors.errorContainer
                            active -> Tint
                            else -> colors.surfaceContainerLow
                        }
                        val outline = when {
                            litSlot -> if (correct) Green else Primary
                            wrong || isOverflowSlot -> colors.error
                            active -> Primary
                            else -> Rule
                        }
                        val slotModifier = Modifier
                            .bringIntoViewRequester(requester)
                            .size(if (slotCount > 8) 26.dp else 33.dp, 48.dp)
                            .background(fill, shape)
                            .border(if (active || isOverflowSlot) 2.dp else 1.dp, outline, shape)
                            .testTag("listen_slot_$index")
                            .then(
                                if (isOverflowSlot) Modifier.semantics { stateDescription = "Đã đạt giới hạn ký tự" }
                                else Modifier
                            )
                        Box(slotModifier, contentAlignment = Alignment.Center) {
                            val typed = value.text.getOrNull(index)
                            val displayed = typed ?: hintPrefix.getOrNull(index)
                            if (displayed != null && (!reveal || litSlot)) {
                                Text(
                                    displayed.toString(),
                                    color = when {
                                        typed == null -> Muted
                                        wrong || isOverflowSlot -> colors.onErrorContainer
                                        else -> Ink
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            if (!isOverflowSlot && active && index >= value.text.length) {
                                val cursorModifier = if (displayed == null) Modifier else {
                                    Modifier.align(Alignment.CenterStart).padding(start = 4.dp)
                                }
                                Box(cursorModifier.size(1.dp, 18.dp).background(Primary))
                            }
                        }
                    }
                }
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) { inner() }
            }
        },
    )
}
