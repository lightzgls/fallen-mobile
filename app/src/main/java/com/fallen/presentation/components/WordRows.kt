package com.fallen.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule

@Composable
internal fun ExamplePassage(sentence: String, translation: String = "", centered: Boolean = false) {
    if (sentence.isBlank() && translation.isBlank()) return
    val colors = MaterialTheme.colorScheme
    val align = if (centered) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start
    Column(
        Modifier.fillMaxWidth().background(colors.surfaceContainerLow, MaterialTheme.shapes.small).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (sentence.isNotBlank()) Text(sentence, Modifier.fillMaxWidth(), color = Ink,
            style = MaterialTheme.typography.bodyMedium, textAlign = align)
        if (translation.isNotBlank()) Text(translation, Modifier.fillMaxWidth(), color = Muted,
            style = MaterialTheme.typography.bodyMedium, textAlign = align)
    }
}

@Composable internal fun WordRow(
    word: Word,
    detail: String,
    onClick: () -> Unit,
    secondaryAction: (() -> Unit)? = null,
    showDivider: Boolean = true,
) {
    WordListItem(
        word.spelling,
        detail,
        onClick,
        Modifier.testTag("word_${word.id}"),
        trailing = secondaryAction?.let { study ->
            {
                IconButton(onClick = study, modifier = Modifier.size(48.dp).testTag("study_from_word_${word.id}")) {
                    FallenIcon(AppIcon.Play, description = "Học từ ${word.spelling}", tint = Primary)
                }
            }
        },
        showDivider = showDivider,
    )
}

@Composable internal fun WordListItem(
    spelling: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
) {
    val preview = remember(spelling, detail) { wordPreview(spelling, detail).ifBlank { "Xem nghĩa và ví dụ" } }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier.fillMaxWidth().heightIn(min = 72.dp)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Xem chi tiết $spelling", onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(spelling, color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preview, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            if (trailing != null) trailing()
            else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Muted) }
        }
        if (showDivider) HorizontalDivider(color = Rule)
    }
}
