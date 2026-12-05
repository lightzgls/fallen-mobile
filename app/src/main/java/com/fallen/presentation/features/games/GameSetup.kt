package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Deck
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.SectionHeading

@Composable
internal fun GameSetup(model: GameViewModel, speech: SpeechPlayer, canAct: Boolean, modifier: Modifier, onSurvival: (() -> Unit)? = null, onSurvivalV4: (() -> Unit)? = null) {
    val defaultBritish = com.fallen.data.local.LocalStudyPreferences.current.britishAccent
    var british by rememberSaveable(defaultBritish) { mutableStateOf(defaultBritish) }
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    val listen = model.mode == GameMode.LISTEN_AND_TYPE
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading("Cách luyện")
                GameMode.entries.forEach { mode ->
                    GameModeOption(mode, selected = model.mode == mode, enabled = canAct) {
                        if (model.mode != mode) model.selectSource(mode, model.deck)
                    }
                }
            }
            if (onSurvival != null) {
                OutlineButton("Sinh tồn từ vựng", enabled = canAct, onClick = onSurvival)
            }
            if (onSurvivalV4 != null) {
                OutlineButton(
                    "Sinh tồn từ vựng V4",
                    modifier = Modifier.testTag("open_survival_v4"),
                    enabled = !model.waitingForWrite,
                    onClick = onSurvivalV4,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading("Nguồn từ")
                Surface(
                    onClick = { choosingSource = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canAct,
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Row(
                        Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FallenIcon(if (model.deck == null) AppIcon.Library else AppIcon.Decks, tint = colors.primary)
                        Text(sourceName(model.deck), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
            if (listen) {
                Column {
                    SectionHeading("Giọng đọc")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(british, { british = true }, { Text("Anh–Anh") },
                            modifier = Modifier.heightIn(min = 48.dp), enabled = canAct)
                        FilterChip(!british, { british = false }, { Text("Anh–Mỹ") },
                            modifier = Modifier.heightIn(min = 48.dp), enabled = canAct)
                    }
                }
            } else {
                Text(
                    "Mỗi lượt 5 cặp, tính điểm lần ghép đầu.",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        GameSetupActions(model, listen, canAct) {
            model.start(if (listen) speech.configuration(british, false) else null)
        }
    }

    if (choosingSource) {
        GameSourceDialog(model.decks, model.deck, { choosingSource = false }) { deck ->
            choosingSource = false
            if (model.deck?.id != deck?.id) model.selectSource(model.mode, deck)
        }
    }
}

@Composable
private fun GameModeOption(mode: GameMode, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val listen = mode == GameMode.LISTEN_AND_TYPE
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Row(
            Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (selected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (selected) colors.onPrimary else colors.primary,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    FallenIcon(if (listen) AppIcon.Listen else AppIcon.Match)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(mode.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (listen) "Nghe và gõ một từ" else "Ghép từ với nghĩa",
                    color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            RadioButton(selected, onClick = null, enabled = enabled)
        }
    }
}

@Composable
private fun GameSetupActions(model: GameViewModel, listen: Boolean, canAct: Boolean, onStart: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val count = model.eligible
    val showError = model.error != null || model.retry != null
    val status = when {
        model.busy && count == null -> "Đang kiểm tra nguồn từ…"
        model.busy -> "Đang chuẩn bị lượt chơi…"
        count == null -> null
        model.ready -> "$count từ phù hợp"
        listen -> "Nguồn này chưa có từ có âm thanh."
        else -> "Có $count từ phù hợp, cần ít nhất 5."
    }
    Surface(color = colors.surface) {
        Column {
            HorizontalDivider(color = colors.outlineVariant)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showError) {
                    ErrorText(model.error ?: "Chưa hoàn tất lượt chơi.", model.retry)
                } else if (status != null) {
                    Text(
                        status,
                        color = if (count != null && !model.ready) colors.error else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                ActionButton(
                    if (listen) "Bắt đầu nghe điền từ" else "Bắt đầu nối nghĩa",
                    enabled = canAct && model.ready,
                    onClick = onStart,
                )
            }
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
                    item { SectionHeading("Bộ hệ thống") }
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

private fun sourceName(deck: Deck?) = deck?.name ?: "Kho cá nhân"
