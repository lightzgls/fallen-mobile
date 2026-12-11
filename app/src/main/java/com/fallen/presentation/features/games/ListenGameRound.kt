package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*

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
            input = TextFieldValue()
            overflowWarning = false
            model.type("", maxLength)
            inputFocus.requestFocus()
        } else {
            overflowWarning = false
            model.checkAnswer()
        }
    }

    Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding().imePadding()) {
        Header("Nghe điền từ", onBack, trailing = {
            TextButton(onStop, enabled = canAct, colors = ButtonDefaults.textButtonColors(containerColor = Tint, contentColor = Primary)) {
                Text("Dừng")
            }
        })
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(model.deck?.name ?: "Kho từ cá nhân", Modifier.weight(1f), color = Muted, style = typography.labelLarge)
                Text("Lượt ${round.order}", color = Primary, style = typography.labelLarge)
            }
            FallenCard(color = Tint) {
                Text("Viết lại từ bạn nghe.", color = Primary, style = typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(question.meaning, color = colors.onPrimaryContainer, style = typography.headlineMedium)
                    if (question.partOfSpeech.isNotBlank()) {
                        Text(partOfSpeechLabel(question.partOfSpeech), color = Muted, style = typography.bodySmall)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("1×" to false, "0,75×" to true).forEach { (label, slow) ->
                    OutlinedButton({ play(slow) }, Modifier.weight(1f).height(48.dp), enabled = voice != null && canAct) {
                        Asset("57071.svg", Modifier.size(20.dp), "Nghe")
                        Spacer(Modifier.width(6.dp))
                        Text(label, color = Primary)
                    }
                }
            }
            audioError?.let { Text(it, color = colors.error, style = typography.bodySmall) }
            Surface(Modifier.fillMaxWidth(), shape = Radius, color = White, border = BorderStroke(1.dp, Rule)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    key(round.id) {
                        ListenAnswer(
                            value = input,
                            length = maxLength,
                            enabled = canAct && !saved,
                            wrong = model.wrong,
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
                        val result = when {
                            model.roundSkipped -> "Đã bỏ qua"
                            question.firstResult == "INCORRECT" -> "Đã sửa đúng"
                            else -> "Đúng"
                        }
                        Text("$result · ${question.spelling}", color = if (model.roundSkipped) Ink else Green, style = typography.titleMedium)
                        when (question.firstResult) {
                            "INCORRECT" -> Text("Kết quả chính thức: Sai lần đầu.", color = Muted, style = typography.bodySmall)
                            "CORRECT" -> Text("Kết quả chính thức: Đúng lần đầu.", color = Muted, style = typography.bodySmall)
                            else -> if (model.roundSkipped) Text("Từ này không nằm trong tỷ lệ đúng.", color = Muted, style = typography.bodySmall)
                        }
                        if (!model.roundSkipped) {
                            val examples by produceState(question.examples, round.id) {
                                value = model.examples(question)
                            }
                            Text("Nghĩa: ${question.meaning}", color = Ink, style = typography.bodyMedium)
                            if (examples.isNotEmpty()) {
                                Text("Ví dụ", color = Ink, style = typography.titleSmall)
                                examples.forEach { example ->
                                    ExamplePassage(example.text, example.translation)
                                }
                            }
                        }
                    } else {
                        TextButton(
                            onClick = model::hint,
                            modifier = Modifier.align(Alignment.End),
                            enabled = canAct && model.canHint,
                        ) {
                            Text("Gợi ý")
                        }
                    }
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.error?.let { Text(it, color = colors.error, style = typography.bodyMedium) }
            model.retry?.let { retry -> TextButton(retry) { Text("Thử lại") } }
        }
        Surface(
            Modifier.fillMaxWidth(), color = White, shadowElevation = 2.dp,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                if (model.wrong && !saved) {
                    Text("Chưa đúng. Hãy thử lại.", Modifier.padding(bottom = 8.dp), color = colors.error, style = typography.bodyMedium)
                } else if (missingAnswer && !saved) {
                    Text(
                        "Hãy nhập đáp án",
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

@Composable
internal fun ListenAnswer(
    value: TextFieldValue,
    length: Int,
    enabled: Boolean,
    wrong: Boolean,
    modifier: Modifier,
    onCheck: () -> Unit,
    enforceMaxLength: Boolean = false,
    overflowWarning: Boolean = false,
    hintPrefix: String = "",
    onChange: (TextFieldValue) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val slotCount = if (enforceMaxLength) {
        length.coerceAtLeast(1)
    } else {
        maxOf(length, value.text.length, if (focused && value.selection.end == value.text.length) value.text.length + 1 else 0)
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
                Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slotCount) { index ->
                        val active = enabled && focused && index == value.selection.end
                        val isOverflowSlot = enforceMaxLength && overflowWarning && !wrong && index == slotCount - 1
                        val reveal = remember { BringIntoViewRequester() }
                        LaunchedEffect(active, isOverflowSlot) { if (active || isOverflowSlot) reveal.bringIntoView() }
                        val fill = when {
                            wrong || isOverflowSlot -> colors.errorContainer
                            active -> Tint
                            else -> colors.surfaceContainerLow
                        }
                        val outline = when {
                            wrong || isOverflowSlot -> colors.error
                            active -> Primary
                            else -> Rule
                        }
                        val slotModifier = Modifier
                            .bringIntoViewRequester(reveal)
                            .size(35.dp, 48.dp)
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
                            if (displayed != null) {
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
