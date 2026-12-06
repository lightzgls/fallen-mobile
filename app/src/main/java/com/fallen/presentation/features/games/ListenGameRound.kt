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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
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
    val voice = model.playback
    val focus = LocalFocusManager.current
    val inputFocus = remember(round.id) { FocusRequester() }
    var input by remember(round.id) { mutableStateOf(TextFieldValue(model.answer)) }
    var audioError by remember(round.id) { mutableStateOf<String?>(null) }
    val saved = model.roundSaved
    val canCheck = canAct && !saved && model.answer.isNotBlank()
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    LaunchedEffect(saved) { if (saved) focus.clearFocus() }

    fun play(slow: Boolean) {
        val config = voice ?: return
        audioError = null
        speech.speak(Word(question.id, 1, question.spelling), config.locale == "en-GB", slow) { audioError = it }
    }

    fun check() {
        if (!canCheck) return
        if (model.wrong) {
            input = TextFieldValue()
            model.type("")
            inputFocus.requestFocus()
        } else model.checkAnswer()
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
                    OutlinedButton(
                        onClick = { play(slow) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            contentDescription = if (slow) "Nghe chậm" else "Nghe tốc độ thường"
                        },
                        enabled = voice != null && canAct,
                    ) {
                        Row(
                            Modifier.clearAndSetSemantics {},
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Asset("57071.svg", Modifier.size(20.dp), null)
                            Spacer(Modifier.width(6.dp))
                            Text(label, color = Primary)
                        }
                    }
                }
            }
            audioError?.let { Text(it, color = colors.error, style = typography.bodySmall) }
            Surface(Modifier.fillMaxWidth(), shape = Radius, color = White, border = BorderStroke(1.dp, Rule)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    key(round.id) {
                        ListenAnswer(
                            input, question.spelling.length, canAct && !saved, model.wrong,
                            Modifier.focusRequester(inputFocus), ::check,
                        ) { value ->
                            if (value.text.length <= 300) {
                                input = value
                                if (value.text != model.answer) model.type(value.text)
                            }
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
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Gợi ý ${model.hintLevel}/3", Modifier.weight(1f), color = Muted, style = typography.labelMedium)
                            TextButton(model::hint, enabled = canAct && model.hintLevel < 3) { Text("Gợi ý", color = Primary) }
                        }
                        if (model.hintLevel > 0) Text("Bắt đầu bằng: ${question.spelling.take(model.hintLevel)}", color = Ink, style = typography.bodyMedium)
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
                }
                ActionButton(
                    if (saved) "Tiếp tục" else if (model.wrong) "Thử lại" else "Kiểm tra",
                    enabled = if (saved) canAct else canCheck,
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
    onChange: (TextFieldValue) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Câu trả lời", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(scroll).clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(maxOf(length, value.text.length, if (focused && value.selection.end == value.text.length) value.text.length + 1 else 0)) { index ->
                    val active = enabled && focused && index == value.selection.end
                    val reveal = remember { BringIntoViewRequester() }
                    LaunchedEffect(active) { if (active) reveal.bringIntoView() }
                    val fill = when {
                        wrong -> colors.errorContainer
                        active -> Tint
                        else -> colors.surfaceContainerLow
                    }
                    val outline = when {
                        wrong -> colors.error
                        active -> Primary
                        else -> Rule
                    }
                    Box(
                        Modifier.bringIntoViewRequester(reveal).size(35.dp, 48.dp).background(fill, shape)
                            .border(if (active) 2.dp else 1.dp, outline, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        value.text.getOrNull(index)?.let {
                            Text(it.toString(), color = if (wrong) colors.onErrorContainer else Ink, style = MaterialTheme.typography.titleMedium)
                        }
                        if (active && index >= value.text.length) Box(Modifier.size(1.dp, 18.dp).background(Primary))
                    }
                }
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = modifier.fillMaxSize().testTag("game_answer")
                    .semantics { contentDescription = "Câu trả lời" }
                    .onFocusChanged { focused = it.isFocused },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onCheck() }),
                decorationBox = { inner -> inner() },
            )
        }
    }
}
