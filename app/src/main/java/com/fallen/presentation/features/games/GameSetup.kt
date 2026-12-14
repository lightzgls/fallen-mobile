package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.*
import kotlinx.coroutines.CancellationException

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
            confirmButton = { TextButton(onClick = { open = false }) { Text("Đóng") } },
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
    DisposableEffect(speech) { onDispose { speech.stop() } }
    LaunchedEffect(speech, listen) {
        if (listen && !initializing) speech.configuration(british, false)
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
        choosingSource = false
        if (deck?.id != source?.id) model.selectSource(model.mode, source)
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PracticeIllustration(listen, words)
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
                            FallenIcon(if (deck == null) AppIcon.Bookmark else AppIcon.Decks, Modifier.padding(10.dp), tint = Primary)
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
                VoicePicker(british, canAct && !initializing, onSelect = {
                    speech.stop()
                    british = it
                }, onPreview = {
                    voiceError = null
                    if (speech.configuration(british, false) == null) {
                        voiceError = missingVoice
                    } else {
                        val sample = words.firstOrNull() ?: Word("voice-preview", 1, "Hello")
                        speech.speak(sample, british) { voiceError = it }
                    }
                })
            } else if (model.decks.isNotEmpty()) {
                TopicChoices(model.decks, deck, canAct, ::select)
            }
        }
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            voiceError?.let { Text(it, color = Muted) }
            model.error?.let { ErrorText(it, model.retry) }
            val switchSource = insufficient && (deck != null || model.decks.isNotEmpty())
            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.medium,
                enabled = canAct && (switchSource || model.ready && (!listen || !initializing)),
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
private fun TopicChoices(decks: List<Deck>, selected: Deck?, enabled: Boolean, select: (Deck) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading("Hoặc chọn chủ đề")
        if (decks.size == 1) {
            val deck = decks.single()
            val active = selected?.id == deck.id
            Surface(
                onClick = { select(deck) },
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, if (active) Primary else Rule),
                color = if (active) Tint else White,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TopicImage(deck, Modifier.size(108.dp, 80.dp))
                    Text(deck.topic.ifBlank { deck.name }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    FallenIcon(if (active) AppIcon.Check else AppIcon.Next, Modifier.padding(end = 14.dp), tint = Primary)
                }
            }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = ((maxWidth - 24.dp) / 3).coerceIn(92.dp, 148.dp)
            LazyRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(decks, key = { it.id }) { deck ->
                    val active = deck.id == selected?.id
                    Column(
                        Modifier.width(width).selectable(active, enabled, Role.RadioButton) { select(deck) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            Modifier.fillMaxWidth().aspectRatio(1.18f),
                            shape = MaterialTheme.shapes.medium,
                            color = Tint,
                            border = if (active) BorderStroke(2.dp, Primary) else null,
                        ) {
                            TopicImage(deck, Modifier.fillMaxSize())
                        }
                        Text(deck.topic.ifBlank { deck.name }, color = if (active) Primary else Ink,
                            style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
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
private fun VoicePicker(british: Boolean, enabled: Boolean, onSelect: (Boolean) -> Unit, onPreview: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeading("Giọng đọc")
        Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, Rule), color = White) {
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                listOf(true, false).forEach { uk ->
                    val active = british == uk
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) Tint else White,
                    ) {
                        Row(
                            Modifier.selectable(active, enabled, Role.RadioButton) {
                                onSelect(uk)
                            }.heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            if (active) FallenIcon(AppIcon.Check, Modifier.size(20.dp), tint = Primary)
                            Text(if (uk) "Anh–Anh" else "Anh–Mỹ", color = if (active) Primary else Ink, style = MaterialTheme.typography.titleMedium)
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
            Text("Nghe thử")
        }
    }
}

@Composable
internal fun GameSourceDialog(decks: List<Deck>, selected: Deck?, onDismiss: () -> Unit, onSelect: (Deck?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn nguồn từ") },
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
        confirmButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Đóng") } },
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
        RadioButton(selected, onClick = null)
        Text(sourceName(deck), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

private fun sourceName(deck: Deck?) = deck?.name ?: "Đã lưu"
