package com.fallen.presentation.features.practice

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.study.StudySessionViewModel
import com.fallen.presentation.features.study.StudyUiState
import com.fallen.presentation.theme.Green
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint

@Composable
internal fun ColumnScope.ReviewPracticeScreen(
    practice: ReviewPractice,
    state: StudyUiState,
    viewModel: StudySessionViewModel,
    onBack: () -> Unit,
) {
    val isMatch = practice.mode == GameMode.MATCH_MEANINGS
    Header(practice.mode.title, onBack, trailing = {
        TextButton(onClick = onBack) { Text(stringResource(R.string.dung), color = Primary) }
    })
    key(practice.roundNumber) {
        val word = if (isMatch) null else practice.words.single()
        var answer by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
        val focus = LocalFocusManager.current
        val check = {
            practice.checkListening(answer.text)
            if (practice.roundComplete) focus.clearFocus()
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().imePadding().testTag("review_practice"),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.buoc_2_2_luyen_tu_vua), color = Muted)
                Text(
                    if (isMatch) "Lượt ${practice.roundNumber}/${practice.roundCount} · ${practice.matched.size}/${practice.words.size} cặp"
                    else "Từ ${practice.roundNumber}/${practice.count}",
                    color = Primary, fontWeight = FontWeight.SemiBold,
                )
                if (word == null) {
                    ReviewMatches(practice)
                } else {
                    ReviewListening(word, practice, state, viewModel, answer, check) { answer = it }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                if (practice.roundComplete) {
                    ActionButton(
                        if (practice.lastRound) "Xem kết quả" else "Tiếp tục",
                        modifier = Modifier.testTag("review_practice_continue"),
                        onClick = viewModel::advanceReviewPractice,
                    )
                } else if (word != null) {
                    ActionButton("Kiểm tra", enabled = answer.text.isNotBlank(), onClick = check)
                    TextButton(
                        onClick = { focus.clearFocus(); viewModel.stopSpeech(); practice.skipListening() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.bo_qua)) }
                }
            }
        }
    }
}

@Composable
private fun ReviewMatches(practice: ReviewPractice) {
    Text(stringResource(R.string.chon_tu_roi_chon_nghia), color = Ink)
    practice.words.zip(practice.meanings).forEach { (word, meaning) ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val selected = practice.selectedId == word.id
            val wordMatched = word.id in practice.matched
            val meaningMatched = meaning.id in practice.matched
            MatchCell(word.spelling, selected, wordMatched, selected && practice.wrongMeaningId != null,
                !wordMatched, Modifier.weight(1f)) { practice.selectWord(word.id) }
            MatchCell(ReviewPractice.meaning(meaning), false, meaningMatched, practice.wrongMeaningId == meaning.id,
                practice.selectedId != null && !meaningMatched, Modifier.weight(1f)) { practice.selectMeaning(meaning.id) }
        }
    }
    if (practice.wrongMeaningId != null) {
        Text(stringResource(R.string.ghep_chua_dung_hay_thu_lai), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ReviewListening(
    word: Word,
    practice: ReviewPractice,
    state: StudyUiState,
    viewModel: StudySessionViewModel,
    answer: TextFieldValue,
    check: () -> Unit,
    onAnswer: (TextFieldValue) -> Unit,
) {
    Text(stringResource(R.string.viet_lai_tu_ban_nghe), color = Ink)
    val meaning = ReviewPractice.meaning(word)
    if (meaning.isNotBlank()) FallenCard(color = Tint) { Text(meaning, color = Ink) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { viewModel.speak(word, state.britishAccent) }) { Text(stringResource(R.string.nghe_1)) }
        TextButton(onClick = { viewModel.speak(word, state.britishAccent, slow = true) }) { Text(stringResource(R.string.nghe_0_75)) }
    }
    state.audioError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    ListenAnswer(answer, word.spelling.length, !practice.roundComplete, practice.listeningAnswer == false,
        Modifier, check) { if (it.text.length <= 300) onAnswer(it) }
    if (practice.roundComplete) {
        val feedback = when (practice.listeningAnswer) {
            true -> "Đúng"
            false -> "Chưa đúng"
            null -> "Đã bỏ qua"
        }
        Text("$feedback · ${word.spelling}", color = if (practice.listeningAnswer == true) Green else Ink)
    }
}
