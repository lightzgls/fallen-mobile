package com.fallen.presentation.features.practice

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*
import kotlinx.coroutines.CancellationException
import com.fallen.domain.model.GameMode
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White

private const val missingVoice = "Thiết bị chưa có giọng này. Hãy thử giọng khác."

@Composable
internal fun GameHelp(mode: GameMode) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        FallenIcon(AppIcon.Info, description = "Cách chơi", tint = Primary)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(mode.title) },
            text = {
                Text(
                    if (mode == GameMode.MATCH_MEANINGS)
                        "Chọn một từ tiếng Anh rồi chạm vào nghĩa tương ứng. Ghép đủ 5 cặp để hoàn thành lượt. Điểm tính theo lần ghép đầu tiên."
                    else
                        "Nghe và gõ từ tiếng Anh. Bạn có thể nghe chậm hoặc dùng gợi ý. Từ bỏ qua không tính vào tỷ lệ đúng."
                )
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.dong)) } },
        )
    }
}

@Composable
internal fun GameSetup(model: GameViewModel, speech: SpeechPlayer, canAct: Boolean, modifier: Modifier) {
    val listen = model.mode == GameMode.LISTEN_AND_TYPE
    val defaultBritish = LocalStudyPreferences.current.britishAccent
    var british by rememberSaveable(defaultBritish) { mutableStateOf(defaultBritish) }
    val initializing by speech.initializing.collectAsState()
    var voiceError by remember(british, model.deck) { mutableStateOf<String?>(null) }
    val speaking by speech.speaking.collectAsState()
    var accents by remember(speech) { mutableStateOf(emptyList<Boolean>()) }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    LaunchedEffect(speech, listen, initializing) {
        if (listen && !initializing) {
            accents = listOf(true, false).filter { speech.configuration(it, false) != null }
            if (british !in accents && accents.isNotEmpty()) british = accents.first()
        }
    }
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    val count = model.eligible
    val insufficient = count != null && !model.ready
    val deck = model.deck
    val words by produceState<List<Word>>(emptyList(), deck, count) {
        value = emptyList()
        if (count != null && count > 0) {
            value = try {
                model.preview()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    fun select(source: Deck?) {
        speech.stop()
        choosingSource = false
        if (deck?.id != source?.id) model.selectSource(model.mode, source)
    }

    val sample = words.firstOrNull() ?: Word("voice-preview", 1, "Hello")
    val canPreview = canAct && !initializing && british in accents
    fun preview() {
        if (!canPreview) return
        voiceError = null
        speech.speak(sample, british) { voiceError = it }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            PracticeIllustration(listen, words, sample.spelling, speaking, canPreview, ::preview)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading("Nguồn từ")
                Surface(
                    onClick = { choosingSource = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canAct,
                    shape = MaterialTheme.shapes.medium,
                    color = White,
                    border = BorderStroke(1.dp, Rule),
                ) {
                    Row(
                        Modifier.heightIn(min = 66.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = MaterialTheme.shapes.small, color = Tint) {
                            if (deck == null) FallenIcon(AppIcon.Bookmark, Modifier.padding(10.dp), tint = Primary)
                            else TopicImage(deck, Modifier.size(72.dp, 56.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(deck?.name ?: "Đã lưu", style = MaterialTheme.typography.titleMedium)
                            if (count != null) Text("$count từ", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (model.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Muted)
                    }
                }
                if (insufficient) {
                    Text(
                        if (listen) "Nguồn này chưa có từ để nghe." else "Cần thêm ${5 - (count ?: 0)} từ để ghép đủ 5 cặp.",
                        color = Muted, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (listen) {
                VoicePicker(british, accents, canPreview, onSelect = {
                    speech.stop()
                    british = it
                }, onPreview = ::preview)
                if (!initializing && accents.isEmpty()) Text(missingVoice, color = Muted)
            }
        }
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            voiceError?.let { Text(it, color = Muted) }
            model.error?.let { ErrorText(it, model.retry) }
            val switchSource = insufficient && (deck != null || model.decks.isNotEmpty())
            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.medium,
                enabled = canAct && (switchSource || model.ready && (!listen || canPreview)),
                onClick = {
                    if (switchSource) choosingSource = true
                    else {
                        speech.stop()
                        val voice = if (listen) speech.configuration(british, false) else null
                        if (listen && voice == null) voiceError = missingVoice
                        else model.start(voice)
                    }
                },
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(if (switchSource) "Chọn nguồn khác" else "Bắt đầu",
                        Modifier.padding(horizontal = 26.dp), style = MaterialTheme.typography.titleMedium)
                    FallenIcon(AppIcon.Next, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }

    if (choosingSource) {
        GameSourceDialog(model.decks, deck, { choosingSource = false }, ::select)
    }
}

@Composable
private fun TopicImage(deck: Deck, modifier: Modifier) {
    Box(modifier) {
        val cover = deck.image ?: when (deck.id) {
            "travel", "food", "daily", "work", "camping" -> "topic-${deck.id}.jpg"
            else -> null
        }
        Asset(cover, Modifier.fillMaxSize(), scale = ContentScale.Crop, fallback = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FallenIcon(AppIcon.Decks, Modifier.size(32.dp), tint = Primary)
            }
        })
    }
}

@Composable
private fun VoicePicker(british: Boolean, accents: List<Boolean>, enabled: Boolean, onSelect: (Boolean) -> Unit, onPreview: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeading("Giọng đọc")
        Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, Rule), color = White) {
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                listOf(true, false).forEach { uk ->
                    val active = british == uk && uk in accents
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) Tint else White,
                    ) {
                        Row(
                            Modifier.selectable(active, enabled && uk in accents, Role.RadioButton) {
                                onSelect(uk)
                            }.heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            if (active) FallenIcon(AppIcon.Check, Modifier.size(20.dp), tint = Primary)
                            Text(if (uk) "Anh–Anh" else "Anh–Mỹ", color = if (uk !in accents) Muted else if (active) Primary else Ink, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        TextButton(
            onClick = onPreview,
            enabled = enabled,
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
        ) {
            FallenIcon(AppIcon.Audio, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nghe_thu))
        }
    }
}

@Composable
internal fun GameSourceDialog(decks: List<Deck>, selected: Deck?, onDismiss: () -> Unit, onSelect: (Deck?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chon_nguon_tu)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp).selectableGroup()) {
                item { GameSourceOption(null, selected == null, onSelect) }
                if (decks.isNotEmpty()) {
                    item { SectionHeading("Chủ đề") }
                    items(decks, key = { it.id }) { deck ->
                        GameSourceOption(deck, selected?.id == deck.id, onSelect)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.dong)) } },
    )
}

@Composable
private fun GameSourceOption(deck: Deck?, selected: Boolean, onSelect: (Deck?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = { onSelect(deck) })
            .heightIn(min = 48.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (deck != null) {
            Surface(shape = MaterialTheme.shapes.small, color = Tint) {
                TopicImage(deck, Modifier.size(48.dp))
            }
        }
        RadioButton(selected, onClick = null)
        Text(sourceName(deck), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

private fun sourceName(deck: Deck?) = deck?.name ?: "Đã lưu"
