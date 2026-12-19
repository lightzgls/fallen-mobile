package com.fallen.presentation.features.survival

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.R
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.SurvivalQuestion
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.LocalStudyPreferences

internal sealed interface SurvivalAnswerReveal {
    data class Choices(val correctIndex: Int, val wrongIndex: Int? = null) : SurvivalAnswerReveal
    data class Spelling(val solution: String) : SurvivalAnswerReveal
}

@Composable
internal fun SurvivalQuestionInput(
    question: SurvivalQuestion,
    roundKey: String,
    enabled: Boolean,
    speech: SpeechPlayer,
    select: (Int) -> Unit,
    spell: (String) -> Unit,
    onCastOrigin: (Offset) -> Unit = {},
    onListeningUnavailable: (() -> Unit)? = null,
    battleStyle: Boolean = false,
    compactBattle: Boolean = false,
    denseBattle: Boolean = false,
    answerReveal: SurvivalAnswerReveal? = null,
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
    val example = question.clue?.takeIf { denseBattle && it.length > 56 && question.challenge != SurvivalChallenge.LISTEN }
    var showingExample by rememberSaveable(roundKey) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FallenIcon(instructionIcon, Modifier.size(18.dp), tint = colors.primary)
        Text(instruction, Modifier.weight(1f).testTag("survival_instruction"), color = colors.primary,
            style = if (denseBattle) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge)
        if (example != null) TextButton(
            onClick = { showingExample = true },
            enabled = enabled || answerReveal == null,
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) { Text(stringResource(R.string.vi_du), style = MaterialTheme.typography.labelSmall) }
    }
    if (example != null && showingExample) {
        AlertDialog(
            onDismissRequest = { showingExample = false },
            title = { Text(stringResource(R.string.cau_vi_du)) },
            text = { Text(example, Modifier.testTag("survival_clue")) },
            confirmButton = { TextButton(onClick = { showingExample = false }) { Text(stringResource(R.string.dong)) } },
        )
    }
    if (question.challenge == SurvivalChallenge.LISTEN) {
        ListeningPrompt(question, roundKey, enabled, speech, battleStyle, onListeningUnavailable)
    } else {
        if (battleStyle) {
            SurvivalQuestionPrompt(question, enabled, speech, denseBattle)
        } else {
            Text(question.prompt, Modifier.testTag("survival_prompt"), style = MaterialTheme.typography.headlineSmall)
        }
        question.clue?.takeIf { example == null }?.let {
            Text(it, Modifier.testTag("survival_clue"), color = colors.onSurfaceVariant,
                style = when {
                    denseBattle -> MaterialTheme.typography.bodySmall.copy(lineHeight = 14.sp)
                    compactBattle -> MaterialTheme.typography.bodySmall
                    else -> MaterialTheme.typography.bodyMedium
                })
        }
    }
    if (question.challenge == SurvivalChallenge.SPELLING) {
        val solution = (answerReveal as? SurvivalAnswerReveal.Spelling)?.solution
        SpellingTiles(question.letters, roundKey, enabled, onCastOrigin, spell, compactBattle, denseBattle, solution)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 275.dp || LocalDensity.current.fontScale >= 1.3f
        val columns = if (compactBattle) 2 else if (compact || question.options.any { it.length > 46 }) 1 else 2
        val spacing = if (compactBattle) 5.dp else 8.dp
        val markedChoices = answerReveal as? SurvivalAnswerReveal.Choices
        val correctIndex = markedChoices?.correctIndex
        val wrongIndex = markedChoices?.wrongIndex
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            question.options.chunked(columns).forEachIndexed { row, options ->
                val rowSize = if (columns == 2) Modifier.heightIn(min = 49.dp).height(IntrinsicSize.Min) else Modifier
                Row(Modifier.fillMaxWidth().then(rowSize), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    options.forEachIndexed { column, option ->
                        val index = row * columns + column
                        val state = when (index) {
                            correctIndex -> AnswerCardState.CORRECT
                            wrongIndex -> AnswerCardState.WRONG
                            else -> if (enabled || answerReveal != null) AnswerCardState.READY else AnswerCardState.DISABLED
                        }
                        val commandSize = if (columns == 2) Modifier.weight(1f).fillMaxHeight() else Modifier.fillMaxWidth()
                        AnswerCommandCard(option, index, state, enabled, commandSize, onCastOrigin, battleStyle, denseBattle) {
                            if (question.challenge == SurvivalChallenge.LISTEN) speech.stop()
                            select(index)
                        }
                    }
                }
            }
        }
    }
}

private val SpeakerKeyColors = SurvivalKeyColors(
    SurvivalBattleColors.Rune, SurvivalBattleColors.Frame, SurvivalBattleColors.Edge, SurvivalBattleColors.Light,
)

@Composable
private fun SurvivalQuestionPrompt(question: SurvivalQuestion, enabled: Boolean, speech: SpeechPlayer, dense: Boolean) {
    val canListen = question.challenge == null && question.direction == "MEANING"
    var unavailable by remember(question.id) { mutableStateOf(false) }
    if (canListen) {
        DisposableEffect(speech) { onDispose { speech.stop() } }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (dense) 40.dp else 54.dp)
            .background(SurvivalBattleColors.Rune, SurvivalKeyRim).padding(2.dp)
            .background(SurvivalBattleColors.PaperInset, SurvivalKeyFace).border(1.dp, SurvivalBattleColors.Light, SurvivalKeyFace)
            .padding(start = 10.dp, end = 4.dp, top = 1.dp, bottom = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            question.prompt, Modifier.weight(1f).padding(vertical = 6.dp).testTag("survival_prompt"),
            textAlign = TextAlign.Center, fontWeight = FontWeight.ExtraBold,
            style = when {
                dense && question.prompt.length > 22 -> MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp)
                dense -> MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp)
                question.prompt.length <= 22 -> MaterialTheme.typography.headlineMedium
                question.prompt.length <= 48 && LocalDensity.current.fontScale < 1.3f -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.bodyLarge
            },
        )
        if (canListen) {
            SurvivalSoundKey(
                Modifier.size(48.dp).testTag("survival_question_audio").semantics { contentDescription = "Nghe phát âm" },
                enabled,
                onClick = {
                    unavailable = false
                    speech.pronounceSurvivalWord(question.id, question.prompt) { unavailable = true }
                },
            )
        }
    }
    if (unavailable) Text(stringResource(R.string.khong_phat_duoc_giong_doc_tieng), style = MaterialTheme.typography.bodySmall)
}

private enum class AnswerCardState(val announcement: String?) {
    READY(null), CORRECT("Đáp án đúng"), WRONG("Đáp án sai"), DISABLED(null),
}

@Composable
private fun AnswerCommandCard(
    answer: String,
    index: Int,
    state: AnswerCardState,
    enabled: Boolean,
    modifier: Modifier,
    onCastOrigin: (Offset) -> Unit,
    battleStyle: Boolean,
    dense: Boolean,
    onClick: () -> Unit,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val card = modifier.testTag("survival_choice_$index")
        .onGloballyPositioned { coordinates = it }
        .semantics { state.announcement?.let { stateDescription = it } }
    val submit = {
        coordinates?.visibleCenter()?.let(onCastOrigin)
        onClick()
    }
    if (battleStyle) {
        SurvivalAnswerKey(answer, index, state, enabled, card, dense, submit)
        return
    }
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motion = LocalStudyPreferences.current.effectiveSurvivalMotion
    val reduceMotion = motion == SurvivalMotion.REDUCED
    val pressScale by animateFloatAsState(if (pressed && !reduceMotion) .975f else 1f, tween(motion.duration(110f)), label = "command press")
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(state, reduceMotion) {
        if (!reduceMotion && state.announcement != null) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(340))
        } else pulse.snapTo(0f)
    }
    val fill = when (state) {
        AnswerCardState.CORRECT -> colors.tertiaryContainer
        AnswerCardState.WRONG -> colors.errorContainer
        AnswerCardState.READY -> colors.surfaceContainerHigh
        AnswerCardState.DISABLED -> colors.surfaceContainerLow
    }
    val ink = when (state) {
        AnswerCardState.CORRECT -> colors.onTertiaryContainer
        AnswerCardState.WRONG -> colors.onErrorContainer
        AnswerCardState.DISABLED -> colors.onSurfaceVariant
        AnswerCardState.READY -> colors.onSurface
    }
    val edge = when {
        state == AnswerCardState.CORRECT || state == AnswerCardState.WRONG -> ink
        pressed -> colors.primary
        else -> colors.outlineVariant
    }
    Surface(
        onClick = submit,
        enabled = enabled, interactionSource = interactions,
        modifier = card.heightIn(min = 59.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                rotationZ = if (state == AnswerCardState.WRONG) -1.2f * pulse.value else 0f
            },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (pressed || state.announcement != null) 2.dp else 1.dp, edge),
        color = fill, contentColor = ink,
    ) {
        Row(
            Modifier.drawWithCache {
                val stroke = 1.dp.toPx()
                val trim = 13.dp.toPx()
                val sheen = Brush.verticalGradient(listOf(edge.copy(alpha = .13f), edge.copy(alpha = 0f)))
                val flare = Brush.radialGradient(
                    listOf(ink.copy(alpha = .31f), ink.copy(alpha = 0f)),
                    center = Offset(0f, size.height / 2f), radius = size.width * .8f,
                )
                onDrawBehind {
                    drawRect(sheen, size = Size(size.width, size.height / 2f))
                    drawLine(edge.copy(alpha = .45f), Offset(size.width - trim * 2f, size.height - stroke), Offset(size.width - trim, size.height - stroke), stroke)
                    if (pulse.value > 0f) drawRect(flare, alpha = pulse.value)
                }
            }.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            when (state) {
                AnswerCardState.CORRECT -> FallenIcon(AppIcon.Check, Modifier.size(17.dp))
                AnswerCardState.WRONG -> FallenIcon(AppIcon.Close, Modifier.size(17.dp))
                else -> Box(Modifier.padding(4.dp).size(8.dp).rotate(45f).border(1.5.dp, edge))
            }
            Text(
                answer, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

private val AnswerKeyColors = SurvivalKeyColors(SurvivalBattleColors.Rune, Color(0xFFF4DEC8), Color(0xFFFFF4E6), SurvivalBattleColors.Ink)
private val WrongAnswerKeyColors = SurvivalKeyColors(Color(0xFF783A35), Color(0xFFF1C0B5), Color(0xFFFFDDD1), Color(0xFF572925))

@Composable
private fun SurvivalAnswerKey(
    answer: String,
    index: Int,
    state: AnswerCardState,
    enabled: Boolean,
    modifier: Modifier,
    dense: Boolean,
    onClick: () -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    val colors = when (state) {
        AnswerCardState.READY -> AnswerKeyColors
        AnswerCardState.DISABLED -> SurvivalDisabledKeyColors
        AnswerCardState.CORRECT -> SurvivalCorrectKeyColors
        AnswerCardState.WRONG -> WrongAnswerKeyColors
    }
    SurvivalPixelKey(
        modifier, colors, enabled, minHeight = 49.dp,
        padding = PaddingValues(horizontal = 6.dp, vertical = if (dense) 2.dp else 4.dp),
        arrangement = Arrangement.spacedBy(7.dp),
        onClick = onClick,
    ) {
        val mark = when (state) {
            AnswerCardState.CORRECT -> SurvivalPixelIcon.Check
            AnswerCardState.WRONG -> SurvivalPixelIcon.Cross
            else -> null
        }
        if (mark != null || !dense) {
            val badgeSize = if (dense) 16.dp else 24.dp
            Box(
                Modifier.size(badgeSize).background(colors.rim, SurvivalKeyFace),
                contentAlignment = Alignment.Center,
            ) {
                if (mark != null) {
                    SurvivalPixelMark(mark, SurvivalBattleColors.Light, Modifier.size(if (dense) 11.dp else 15.dp))
                } else {
                    Text(
                        ('A' + index).toString(), color = SurvivalBattleColors.Light,
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        Text(
            answer, Modifier.weight(1f), color = colors.ink, fontWeight = FontWeight.Bold,
            style = if (dense) MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp) else MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ListeningPrompt(
    question: SurvivalQuestion,
    roundKey: String,
    enabled: Boolean,
    speech: SpeechPlayer,
    battleStyle: Boolean,
    onListeningUnavailable: (() -> Unit)?,
) {
    val text = question.audioText ?: return
    var unavailable by rememberSaveable(roundKey) { mutableStateOf(false) }
    DisposableEffect(roundKey, speech) { onDispose { speech.stop() } }
    val play = {
        unavailable = false
        speech.pronounceSurvivalWord(question.id, text) { unavailable = true }
    }
    if (battleStyle) {
        SurvivalSoundKey(Modifier.testTag("survival_listen_audio"), enabled, label = "Nghe từ", onClick = play)
    } else {
        OutlineButton("Nghe từ", enabled = enabled, onClick = play)
    }
    if (unavailable) {
        Text(stringResource(R.string.khong_phat_duoc_am_thanh_ban))
        question.clue?.let { Text(it, Modifier.testTag("survival_clue")) }
        onListeningUnavailable?.let { retry ->
            if (battleStyle) SurvivalListeningFallback(enabled, retry)
            else OutlineButton("Đổi sang chọn từ", enabled = enabled, onClick = retry)
        }
    }
}

@Composable
private fun SurvivalSoundKey(modifier: Modifier, enabled: Boolean, label: String? = null, onClick: () -> Unit) {
    val colors = if (enabled) SpeakerKeyColors else SurvivalDisabledKeyColors
    SurvivalPixelKey(
        modifier, colors, enabled, minHeight = 48.dp, padding = PaddingValues(0.dp),
        arrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), onClick = onClick,
    ) {
        SurvivalPixelMark(SurvivalPixelIcon.Speaker, colors.ink, Modifier.size(22.dp))
        if (label != null) {
            Text(label, color = colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun SurvivalListeningFallback(enabled: Boolean, onClick: () -> Unit) {
    SurvivalQuestionTextKey("Đổi sang chọn từ", Modifier, AnswerKeyColors, enabled, onClick)
}

internal fun SpeechPlayer.pronounceSurvivalWord(id: String, text: String, onUnavailable: () -> Unit) {
    val voice = configuration(false, false) ?: configuration(true, false)
    if (voice == null) onUnavailable()
    else speak(Word(id, 1, text), voice.locale == "en-GB") { onUnavailable() }
}

@Composable
private fun SpellingTiles(
    letters: List<String>,
    roundKey: String,
    enabled: Boolean,
    onCastOrigin: (Offset) -> Unit,
    spell: (String) -> Unit,
    compactBattle: Boolean,
    dense: Boolean,
    solution: String?,
) {
    var picked by rememberSaveable(roundKey) { mutableStateOf(emptyList<Int>()) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    val spelled = Modifier.fillMaxWidth().testTag("survival_spelled")
        .onGloballyPositioned { coordinates = it }.semantics(mergeDescendants = true) {
            stateDescription = when {
                solution != null -> "Đáp án đúng"
                else -> "Đã ghép ${picked.size} trên ${letters.size} chữ"
            }
        }
    if (compactBattle) {
        FlowRow(
            spelled,
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            letters.indices.forEach { slot ->
                val letter = if (solution == null) picked.getOrNull(slot)?.let(letters::get) else solution.getOrNull(slot)?.toString()
                val fill = when {
                    letter == null -> SurvivalBattleColors.PaperInset
                    solution != null -> SurvivalCorrectKeyColors.face
                    else -> SurvivalBattleColors.Paper
                }
                Box(
                    Modifier.sizeIn(minWidth = if (dense) 21.dp else 26.dp, minHeight = 30.dp)
                        .background(fill, SurvivalKeyFace)
                        .border(1.dp, SurvivalBattleColors.Frame, SurvivalKeyFace).padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (letter == null) {
                        Box(Modifier.size(9.dp, 1.dp).background(SurvivalBattleColors.Edge))
                    } else {
                        Text(letter.uppercase(), color = if (solution != null) SurvivalCorrectKeyColors.ink else ink,
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    } else FlowRow(
        spelled,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        letters.indices.forEach { slot ->
            val letter = picked.getOrNull(slot)?.let(letters::get)
            Surface(
                color = if (letter == null) colors.surfaceContainerLow else colors.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (letter == null) colors.outlineVariant else ink),
                shape = MaterialTheme.shapes.small,
            ) {
                Box(Modifier.sizeIn(minWidth = 30.dp, minHeight = 40.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                    Text(letter?.uppercase().orEmpty(), color = ink, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    // Six keys a row in battle, sized from the pixels actually left so padding rounding cannot push one to a
    // third row and the Delete and Strike keys below the fold.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val keyWidth = with(LocalDensity.current) { minOf(48.dp, (constraints.maxWidth / 6).toDp()) }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (compactBattle) Arrangement.Center else Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactBattle) 2.dp else 6.dp),
        ) {
            letters.forEachIndexed { index, letter ->
                val available = index !in picked
                val label = if (available) letter.uppercase() else "·"
                val pick: () -> Unit = { if (enabled && index !in picked) picked = picked + index }
                val tile = Modifier.testTag("survival_letter_$index")
                if (compactBattle) {
                    SurvivalQuestionTextKey(label, tile.width(keyWidth), AnswerKeyColors, enabled && available, pick)
                } else {
                    Surface(
                        onClick = pick,
                        enabled = enabled && available,
                        modifier = tile.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        shape = MaterialTheme.shapes.small,
                        color = if (available) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
    if (enabled) {
        val complete = picked.isNotEmpty() && picked.size == letters.size
        val submit: () -> Unit = {
            if (picked.isNotEmpty() && picked.size == letters.size) {
                coordinates?.visibleCenter()?.let(onCastOrigin)
                spell(picked.joinToString("") { letters[it] })
            }
        }
        if (compactBattle) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SurvivalQuestionTextKey("Xóa chữ", Modifier.weight(1f), SpeakerKeyColors, picked.isNotEmpty()) {
                    picked = picked.dropLast(1)
                }
                SurvivalQuestionTextKey("Ra đòn", Modifier.weight(1.35f), SurvivalAttackKeyColors, complete, submit)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ picked = picked.dropLast(1) }, enabled = picked.isNotEmpty()) { Text(stringResource(R.string.xoa_chu)) }
            }
            ActionButton("Ra đòn", enabled = complete, onClick = submit)
        }
    }
}

@Composable
private fun SurvivalQuestionTextKey(label: String, modifier: Modifier, palette: SurvivalKeyColors, enabled: Boolean, onClick: () -> Unit) {
    val colors = if (enabled) palette else SurvivalDisabledKeyColors
    SurvivalPixelKey(
        modifier, colors, enabled, minHeight = 48.dp,
        padding = PaddingValues(horizontal = 4.dp, vertical = 3.dp),
        arrangement = Arrangement.Center, onClick = onClick,
    ) {
        Text(label, color = colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

private fun LayoutCoordinates.visibleCenter() = if (isAttached) boundsInRoot().takeUnless { it.isEmpty }?.center else null
