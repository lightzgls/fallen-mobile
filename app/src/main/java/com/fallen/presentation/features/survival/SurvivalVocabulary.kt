package com.fallen.presentation.features.survival

import androidx.compose.ui.res.stringResource
import com.fallen.R
import com.fallen.domain.port.SurvivalRepository
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.model.partOfSpeechLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.fallen.domain.model.SurvivalVocabularyWord

@Composable
internal fun SurvivalVocabularyButton(enabled: Boolean, open: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        SurvivalPixelKey(
            Modifier.size(48.dp).testTag("survival_open_vocabulary").semantics { contentDescription = "Từ vừa gặp" },
            SurvivalKeyColors(SurvivalBattleColors.Rune, SurvivalBattleColors.Edge, SurvivalBattleColors.Night, SurvivalBattleColors.Light),
            enabled, 48.dp, PaddingValues(8.dp), Arrangement.Center, open,
        ) { SurvivalPixelMark(SurvivalPixelIcon.BookPlus, SurvivalBattleColors.Light, Modifier.size(28.dp)) }
    }
}

@Composable
internal fun SurvivalVocabularySheet(
    runId: String,
    store: SurvivalRepository,
    speech: SpeechPlayer,
    savedWordIds: Set<String>,
    save: suspend (Word) -> Unit,
    dismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var words by remember(runId) { mutableStateOf<List<SurvivalVocabularyWord>?>(null) }
    var selected by remember(runId) { mutableStateOf<String?>(null) }
    var saving by remember(runId) { mutableStateOf<String?>(null) }
    var error by remember(runId) { mutableStateOf<String?>(null) }
    var retry by remember(runId) { mutableIntStateOf(0) }
    var others by remember(runId) { mutableStateOf(false) }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    LaunchedEffect(runId, retry) {
        error = null
        try {
            words = store.vocabulary(runId)
            selected = words?.lastOrNull { it.primary }?.key ?: words?.firstOrNull()?.key
        } catch (failure: CancellationException) { throw failure }
        catch (_: Exception) { error = "Chưa tải được từ. Hãy thử lại." }
    }
    Dialog(onDismissRequest = { if (saving == null) dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp)
                .widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxHeight * .85f)
                .verticalScroll(rememberScrollState()).testTag("survival_vocabulary_sheet")) {
                SurvivalCommandBoard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.tu_vua_gap), Modifier.weight(1f), color = SurvivalBattleColors.Ink,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        VocabularyKey("Đóng", Modifier.size(48.dp).semantics { contentDescription = "Đóng" }, saving == null,
                            SurvivalPixelIcon.Cross, iconOnly = true, click = dismiss)
                    }
                    when {
                        words == null && error == null -> Text(stringResource(R.string.dang_tai_tu), Modifier.padding(vertical = 20.dp))
                        words == null -> {
                            Text(error.orEmpty(), color = SurvivalBattleColors.Ink)
                            VocabularyKey("Thử lại", Modifier.fillMaxWidth(), true) { retry++ }
                        }
                        words!!.isEmpty() -> Text(stringResource(R.string.tra_loi_mot_cau_de_xem), Modifier.padding(vertical = 20.dp))
                        else -> {
                            val answer = words!!.lastOrNull { it.primary } ?: words!!.first()
                            if (others) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    words!!.forEach { item ->
                                        val saved = item.saved || item.word.id in savedWordIds
                                        VocabularyKey(item.word.spelling + if (saved) " ✓" else "", Modifier.widthIn(min = 100.dp, max = 160.dp), true,
                                            active = item.key == selected) { selected = item.key; error = null; speech.stop() }
                                    }
                                }
                            }
                            val item = words!!.firstOrNull { it.key == selected } ?: answer
                            val meaning = item.word.meanings.first { it.id == item.senseId }
                            val saved = item.saved || item.word.id in savedWordIds
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(item.word.spelling, color = SurvivalBattleColors.Ink, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (item.word.phonetic.isNotBlank()) Text(item.word.phonetic, color = SurvivalBattleColors.Rune)
                                    VocabularyKey("Nghe phát âm", Modifier.size(48.dp).semantics { contentDescription = "Nghe ${item.word.spelling}" }, true,
                                        SurvivalPixelIcon.Speaker, iconOnly = true) {
                                        speech.pronounceSurvivalWord(item.word.id, item.word.spelling) { error = "Thiết bị chưa có giọng đọc phù hợp." }
                                    }
                                }
                                Text(partOfSpeechLabel(meaning.partOfSpeech), color = SurvivalBattleColors.Frame, style = MaterialTheme.typography.labelLarge)
                                Text(meaning.text, color = SurvivalBattleColors.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                if (meaning.example.isNotBlank()) {
                                    Column(Modifier.fillMaxWidth().background(SurvivalBattleColors.PaperInset, SurvivalKeyRim)
                                        .border(1.dp, SurvivalBattleColors.Edge, SurvivalKeyRim).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(meaning.example, color = SurvivalBattleColors.Ink, fontWeight = FontWeight.Bold)
                                        if (meaning.translation.isNotBlank()) Text(meaning.translation, color = SurvivalBattleColors.Rune)
                                    }
                                }
                            }
                            if (words!!.size > 1) {
                                VocabularyKey(if (others) "Ẩn các từ khác" else "Các từ khác", Modifier.fillMaxWidth(), true) {
                                    if (others) selected = answer.key
                                    others = !others
                                }
                            }
                            error?.let { Text(it, color = SurvivalBattleColors.Ink, modifier = Modifier.testTag("survival_vocabulary_error")) }
                            VocabularyKey(
                                when { saved -> "Đã lưu"; saving == item.word.id -> "Đang lưu…"; else -> "Lưu từ" },
                                Modifier.fillMaxWidth().testTag("survival_save_word"), !saved && saving == null,
                                if (saved) SurvivalPixelIcon.Check else SurvivalPixelIcon.BookPlus, gold = !saved, active = saved,
                            ) {
                                saving = item.word.id
                                error = null
                                scope.launch {
                                    try {
                                        save(item.word)
                                        words = words?.map { if (it.word.id == item.word.id) it.copy(saved = true) else it }
                                    } catch (failure: CancellationException) { throw failure }
                                    catch (_: Exception) { error = "Chưa lưu được từ. Bấm Lưu từ để thử lại." }
                                    finally { saving = null }
                                }
                            }
                            if (saved) Text(stringResource(R.string.da_co_trong_bo_tu_cua), color = SurvivalBattleColors.Rune, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VocabularyKey(
    label: String, modifier: Modifier, enabled: Boolean,
    icon: SurvivalPixelIcon? = null, iconOnly: Boolean = false, gold: Boolean = false, active: Boolean = false,
    click: () -> Unit,
) {
    val colors = when {
        gold -> SurvivalAttackKeyColors
        active -> SurvivalKeyColors(SurvivalBattleColors.Rune, SurvivalBattleColors.Edge, SurvivalBattleColors.Night, SurvivalBattleColors.Light)
        else -> SurvivalKeyColors(SurvivalBattleColors.Paper, SurvivalBattleColors.Light, SurvivalBattleColors.Frame, SurvivalBattleColors.Ink)
    }
    SurvivalPixelKey(modifier, colors, enabled, 48.dp, PaddingValues(10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), click) {
        icon?.let { SurvivalPixelMark(it, colors.ink, Modifier.size(22.dp)) }
        if (!iconOnly) Text(label, color = colors.ink, fontWeight = FontWeight.Bold)
    }
}
