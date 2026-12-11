package com.fallen.presentation.features.games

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
import com.fallen.core.errors.LearningException
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.partOfSpeechLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class V4VocabularyWord(val word: Word, val senseId: String, val primary: Boolean, val saved: Boolean) {
    val key get() = "${word.id}/$senseId"
}

internal fun decodeV4Vocabulary(response: Map<String, Any?>): List<V4VocabularyWord> {
    val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
    return items.map { value ->
        val row = value.asMap()
        val word = LearningResponseMapper.word(row["word"].asMap())
        val sense = row["senseId"] as? String ?: throw LearningException("INVALID_RESPONSE")
        if (word.meanings.none { it.id == sense }) throw LearningException("INVALID_RESPONSE")
        V4VocabularyWord(word, sense, row["primary"] as? Boolean ?: throw LearningException("INVALID_RESPONSE"),
            row["saved"] as? Boolean ?: throw LearningException("INVALID_RESPONSE"))
    }
}

@Composable
internal fun SurvivalV4VocabularyButton(enabled: Boolean, open: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        SurvivalV4PixelKey(
            Modifier.size(48.dp).testTag("v4_open_vocabulary").semantics { contentDescription = "Từ vừa gặp" },
            V4KeyColors(V4BattleColors.Rune, V4BattleColors.Edge, V4BattleColors.Night, V4BattleColors.Light),
            enabled, 48.dp, PaddingValues(8.dp), Arrangement.Center, open,
        ) { V4PixelMark(V4PixelIcon.BookPlus, V4BattleColors.Light, Modifier.size(28.dp)) }
    }
}

@Composable
internal fun SurvivalV4VocabularySheet(
    runId: String,
    store: SurvivalV4Store,
    speech: SpeechPlayer,
    savedWordIds: Set<String>,
    save: suspend (Word) -> Unit,
    dismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var words by remember(runId) { mutableStateOf<List<V4VocabularyWord>?>(null) }
    var selected by remember(runId) { mutableStateOf<String?>(null) }
    var saving by remember(runId) { mutableStateOf<String?>(null) }
    var error by remember(runId) { mutableStateOf<String?>(null) }
    var retry by remember(runId) { mutableStateOf(0) }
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
                .verticalScroll(rememberScrollState()).testTag("v4_vocabulary_sheet")) {
                SurvivalV4CommandBoard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Từ vừa gặp", Modifier.weight(1f), color = V4BattleColors.Ink,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        VocabularyKey("Đóng", Modifier.size(48.dp).semantics { contentDescription = "Đóng" }, saving == null,
                            V4PixelIcon.Cross, iconOnly = true, click = dismiss)
                    }
                    when {
                        words == null && error == null -> Text("Đang tải từ…", Modifier.padding(vertical = 20.dp))
                        words == null -> {
                            Text(error.orEmpty(), color = V4BattleColors.Ink)
                            VocabularyKey("Thử lại", Modifier.fillMaxWidth(), true) { retry++ }
                        }
                        words!!.isEmpty() -> Text("Trả lời một câu để xem từ vừa gặp.", Modifier.padding(vertical = 20.dp))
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
                                Text(item.word.spelling, color = V4BattleColors.Ink, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (item.word.phonetic.isNotBlank()) Text(item.word.phonetic, color = V4BattleColors.Rune)
                                    VocabularyKey("Nghe phát âm", Modifier.size(48.dp).semantics { contentDescription = "Nghe ${item.word.spelling}" }, true,
                                        V4PixelIcon.Speaker, iconOnly = true) {
                                        speech.pronounceSurvivalWord(item.word.id, item.word.spelling) { error = "Thiết bị chưa có giọng đọc phù hợp." }
                                    }
                                }
                                Text(partOfSpeechLabel(meaning.partOfSpeech), color = V4BattleColors.Frame, style = MaterialTheme.typography.labelLarge)
                                Text(meaning.text, color = V4BattleColors.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                if (meaning.example.isNotBlank()) {
                                    Column(Modifier.fillMaxWidth().background(V4BattleColors.PaperInset, V4KeyRim)
                                        .border(1.dp, V4BattleColors.Edge, V4KeyRim).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(meaning.example, color = V4BattleColors.Ink, fontWeight = FontWeight.Bold)
                                        if (meaning.translation.isNotBlank()) Text(meaning.translation, color = V4BattleColors.Rune)
                                    }
                                }
                            }
                            if (words!!.size > 1) {
                                VocabularyKey(if (others) "Ẩn các từ khác" else "Các từ khác", Modifier.fillMaxWidth(), true) {
                                    if (others) selected = answer.key
                                    others = !others
                                }
                            }
                            error?.let { Text(it, color = V4BattleColors.Ink, modifier = Modifier.testTag("v4_vocabulary_error")) }
                            VocabularyKey(
                                when { saved -> "Đã lưu"; saving == item.word.id -> "Đang lưu…"; else -> "Lưu từ" },
                                Modifier.fillMaxWidth().testTag("v4_save_word"), !saved && saving == null,
                                if (saved) V4PixelIcon.Check else V4PixelIcon.BookPlus, gold = !saved, active = saved,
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
                            if (saved) Text("Đã có trong bộ từ của bạn", color = V4BattleColors.Rune, style = MaterialTheme.typography.bodySmall)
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
    icon: V4PixelIcon? = null, iconOnly: Boolean = false, gold: Boolean = false, active: Boolean = false,
    click: () -> Unit,
) {
    val colors = when {
        gold -> V4AttackKeyColors
        active -> V4KeyColors(V4BattleColors.Rune, V4BattleColors.Edge, V4BattleColors.Night, V4BattleColors.Light)
        else -> V4KeyColors(V4BattleColors.Paper, V4BattleColors.Light, V4BattleColors.Frame, V4BattleColors.Ink)
    }
    SurvivalV4PixelKey(modifier, colors, enabled, 48.dp, PaddingValues(10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), click) {
        icon?.let { V4PixelMark(it, colors.ink, Modifier.size(22.dp)) }
        if (!iconOnly) Text(label, color = colors.ink, fontWeight = FontWeight.Bold)
    }
}
