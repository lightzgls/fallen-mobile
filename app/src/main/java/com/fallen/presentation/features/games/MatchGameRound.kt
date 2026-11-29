package com.fallen.presentation.features.games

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
import androidx.compose.runtime.Composable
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

private val WrongInk: Color @Composable get() = MaterialTheme.colorScheme.error
private val WrongTint: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
private val MatchTint: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer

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
    val meanings = if (saved) round.questions else model.meaningOrder

    Column(Modifier.fillMaxSize().background(Paper)) {
        Header(if (saved) "Nối nghĩa · hoàn tất" else "Nối nghĩa", onBack, trailing = {
            if (!saved) TextButton(onStop, enabled = canAct) { Text("Dừng", color = Primary) }
        })
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("${model.deck?.name ?: "Kho từ cá nhân"} · Lượt ${round.order}", color = Muted, fontSize = 13.sp)
            Text(if (saved) "Đã nối xong lượt này." else "Chọn từ, rồi chọn nghĩa.", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("$matches / ${round.questions.size} cặp", color = Primary, fontWeight = FontWeight.SemiBold)
            round.questions.zip(meanings).forEach { (word, meaning) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val selected = model.selected?.id == word.id
                    val matchedWord = saved || word.id in model.matched
                    val matchedMeaning = saved || meaning.id in model.matched
                    MatchCell(word.spelling, selected, matchedWord, selected && model.wrong, canAct && !matchedWord, Modifier.weight(1f)) {
                        model.selectWord(word)
                    }
                    MatchCell(meaning.meaning, false, matchedMeaning, model.wrongMeaningId == meaning.id,
                        canAct && model.selected != null && !matchedMeaning, Modifier.weight(1f)) {
                        model.selectMeaning(meaning)
                    }
                }
            }
            if (saved) {
                val correct = round.questions.count { it.firstResult == "CORRECT" }
                Text("Đã lưu lượt ${round.order} · $correct/${round.questions.size} từ đúng lần đầu.", color = Green)
            } else if (model.wrong) {
                Text("Ghép chưa đúng. Kết quả lần đầu được giữ để tính điểm.", color = WrongInk)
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
                        ActionButton("Tiếp tục lượt mới", onClick = model::next)
                        OutlineButton("Thoát và xem tổng kết", onClick = model::end)
                    } else {
                        ActionButton("Xem kết quả lượt", onClick = model::completeMatch)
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
    val fill = when {
        matched -> MatchTint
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
        modifier.heightIn(min = 64.dp).clip(Radius).background(fill).border(1.dp, border, Radius)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected || matched }.padding(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(if (matched) "✓ $label" else label, color = Ink, fontSize = 14.sp)
    }
}
