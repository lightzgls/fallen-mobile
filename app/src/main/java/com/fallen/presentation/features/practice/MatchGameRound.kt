package com.fallen.presentation.features.practice

import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.fallen.presentation.theme.LocalStudyPreferences
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.components.*
import com.fallen.domain.model.GameRound
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Green
import com.fallen.presentation.theme.SuccessSurface
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.Radius

private val WrongInk: Color @Composable get() = MaterialTheme.colorScheme.error
private val WrongTint: Color @Composable get() = MaterialTheme.colorScheme.errorContainer

@Composable
internal fun MatchGameRound(
    model: GameViewModel,
    round: GameRound,
    canAct: Boolean,
    onBack: () -> Unit,
    onStop: () -> Unit,
) {
    val saved = model.roundSaved
    val matches = if (saved) round.questions.size else model.matched.size
    val meanings = model.meaningOrder
    val prefs = LocalStudyPreferences.current
    val haptic = LocalHapticFeedback.current
    val centers = remember(round.id) { mutableStateMapOf<String, Float>() }
    var link by remember(round.id) { mutableStateOf<Pair<String, String>?>(null) }
    val progress = remember { Animatable(0f) }
    var mistake by remember(round.id) { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(link) {
        if (link == null) return@LaunchedEffect
        progress.snapTo(0f)
        if (!prefs.reduceMotion) progress.animateTo(1f, tween(260))
        else progress.snapTo(1f)
        delay(240)
        link = null
    }
    LaunchedEffect(mistake) {
        if (mistake == 0) return@LaunchedEffect
        if (!prefs.reduceMotion) shake.animateTo(0f, keyframes {
            durationMillis = 250
            -5f at 50
            5f at 110
            -3f at 175
        }) else delay(250)
        mistake = 0
    }
    Column(Modifier.fillMaxSize().background(Paper)) {
        RoundHeader(model, round, canAct, onBack, onStop)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(round.questions.size) { index ->
                    Box(Modifier.weight(1f).height(6.dp).clip(Radius).background(if (index < matches) Primary else Rule))
                }
                Text("$matches / ${round.questions.size} cặp", color = Primary, style = MaterialTheme.typography.titleSmall)
            }
            Box(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    round.questions.zip(meanings).forEach { (word, meaning) ->
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min).onGloballyPositioned {
                                centers[word.id] = it.positionInParent().y + it.size.height / 2f
                            },
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                        ) {
                            val selected = model.selected?.id == word.id
                            val bad = mistake != 0 && model.wrong
                            val cell = Modifier.weight(1f).fillMaxHeight()
                            MatchCell(word.spelling, selected, saved || word.id in model.matched,
                                selected && bad, canAct && !saved && word.id !in model.matched,
                                cell.offset { IntOffset(if (selected && bad) shake.value.dp.roundToPx() else 0, 0) }) {
                                model.selectWord(word)
                            }
                            val wrong = bad && model.wrongMeaningId == meaning.id
                            MatchCell(meaning.meaning, false, saved || meaning.id in model.matched,
                                wrong, canAct && !saved && model.selected != null && meaning.id !in model.matched,
                                cell.offset { IntOffset(if (wrong) shake.value.dp.roundToPx() else 0, 0) }) {
                                val from = model.selected ?: return@MatchCell
                                model.selectMeaning(meaning)
                                if (model.wrong) {
                                    mistake++
                                    if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.Reject)
                                } else {
                                    link = from.id to word.id
                                    if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    if (model.matched.size == round.questions.size) model.completeMatch()
                                }
                            }
                        }
                    }
                }
                val color = Green
                Canvas(Modifier.matchParentSize()) {
                    val pair = link ?: return@Canvas
                    val start = Offset(center.x - 14.dp.toPx(), centers[pair.first] ?: return@Canvas)
                    val end = Offset(center.x + 14.dp.toPx(), centers[pair.second] ?: return@Canvas)
                    val tip = start + (end - start) * progress.value
                    drawLine(color, start, tip, 2.dp.toPx(), StrokeCap.Round)
                    drawCircle(color, 4.dp.toPx(), tip)
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.error?.let { Text(it, color = WrongInk) }
            model.retry?.let { OutlineButton("Thử lại", onClick = it) }
        }
        if (saved || matches == round.questions.size) {
            Column(Modifier.fillMaxWidth().background(White).padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canAct) {
                    if (saved) {
                        ActionButton("Tiếp tục", onClick = model::next)
                        OutlineButton("Xem kết quả", onClick = model::end)
                    } else {
                        ActionButton("Thử lại", onClick = model::completeMatch)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MatchCell(
    label: String,
    selected: Boolean,
    matched: Boolean,
    wrong: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val reduced = LocalStudyPreferences.current.reduceMotion
    val scale by animateFloatAsState(if (matched) .97f else 1f, tween(if (reduced) 0 else 160), label = "pair")
    val fill = when {
        matched -> SuccessSurface
        wrong -> WrongTint
        selected -> Tint
        else -> White
    }
    val border = when {
        matched -> Green
        wrong -> WrongInk
        selected -> Primary
        else -> Rule
    }
    Box(
        modifier.heightIn(min = 76.dp).graphicsLayer {
            scaleX = scale
            scaleY = scale
            if (selected && !reduced) translationY = -3.dp.toPx()
        }.clip(Radius).background(fill).border(1.dp, border, Radius)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected || matched }.padding(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(if (matched) "✓ $label" else label, color = Ink, style = MaterialTheme.typography.titleSmall)
    }
}
