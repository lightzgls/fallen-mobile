package com.fallen.presentation.features.dictionary

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.theme.FallenFont
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.WordForm
import com.fallen.presentation.components.*

internal val DictionaryFont = FallenFont

@Composable
internal fun DictionaryEntryHeading(
    spelling: String,
    phonetic: String,
    direction: String?,
    saved: Boolean,
    tag: String,
    onSave: () -> Unit,
    pronunciation: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FallenCard(color = colors.primaryContainer) {
        if (direction != null) Text(direction, color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(spelling, Modifier.semantics { heading() }, color = colors.onPrimaryContainer,
                    style = MaterialTheme.typography.displayMedium,
                    fontFamily = if (direction == "Việt–Anh") DictionaryFont else FontFamily.Serif)
                if (phonetic.isNotBlank()) Text(phonetic, color = colors.onPrimaryContainer, style = MaterialTheme.typography.bodyLarge)
            }
            IconButton(onClick = onSave, modifier = Modifier.size(48.dp).background(colors.surface, RoundedCornerShape(16.dp))
                .testTag(tag).semantics { contentDescription = if (saved) "Đã lưu" else "Lưu từ" }) {
                FallenIcon(if (saved) AppIcon.Saved else AppIcon.Bookmark, tint = Primary)
            }
        }
        pronunciation()
    }
}

@Composable
internal fun DictionaryMeanings(senses: List<DictionarySense>, title: String = "Nghĩa của từ", tagPrefix: String = "dictionary_sense") {
    if (senses.isEmpty()) return
    FallenCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleLarge)
            Text("${senses.size} nghĩa", color = Muted, style = MaterialTheme.typography.labelMedium)
        }
        senses.forEachIndexed { index, sense ->
            key(index, sense) {
                if (index > 0) HorizontalDivider(color = Rule)
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("${tagPrefix}_$index"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)) {
                        Text(sense.label.replaceFirstChar { it.uppercase() }, color = Primary, style = MaterialTheme.typography.labelLarge)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${index + 1}", Modifier.widthIn(min = 16.dp), color = Muted, style = MaterialTheme.typography.labelLarge)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(sense.text, color = Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            sense.englishGlosses.forEach { Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium) }
                            sense.examples.forEach { ExamplePassage(it.text, it.translation) }
                        }
                    }
                }
            }
        }
    }
}

private val relatedTabs = listOf(
    ConnectionType.SYNONYM to "Đồng nghĩa",
    ConnectionType.ANTONYM to "Trái nghĩa",
    ConnectionType.COLLOCATION to "Cụm từ",
    ConnectionType.WORD_FAMILY to "Họ từ",
)

@Composable internal fun DictionaryRelatedTabs(selected: ConnectionType, onSelect: (ConnectionType) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Từ liên quan")
        BoxWithConstraints(
            Modifier.fillMaxWidth().background(colors.surfaceContainer, shape).padding(4.dp),
        ) {
            val tabWidth = maxWidth / relatedTabs.size
            val selectedIndex = relatedTabs.indexOfFirst { (type, _) -> type == selected }
            val indicatorOffset by animateDpAsState(tabWidth * selectedIndex, tween(220), label = "Related tab")
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(tabWidth).fillMaxHeight().background(colors.primaryContainer, shape))
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
                relatedTabs.forEach { (type, label) ->
                    val active = type == selected
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight().clip(shape)
                            .selectable(selected = active, role = Role.Tab, onClick = { onSelect(type) })
                            .testTag("relation_${type.name}").padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, textAlign = TextAlign.Center,
                            color = if (active) colors.primary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable internal fun LocalDictionaryRelated(related: Map<ConnectionType, List<DictionaryRelatedGroup>>, entryKey: String) {
    var selected by androidx.compose.runtime.saveable.rememberSaveable(entryKey) { mutableStateOf(ConnectionType.SYNONYM) }
    val groups = related[selected].orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DictionaryRelatedTabs(selected) { selected = it }
        if (groups.isEmpty()) {
            Text("Chưa có dữ liệu cho mục này.", color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
        }
        groups.forEach { group ->
            if (group.label.isNotBlank()) {
                Text(group.label, color = Ink, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
            }
            Text(group.text, Modifier.fillMaxWidth(), color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

@Composable internal fun DictionaryWordForms(forms: List<WordForm>) {
    if (forms.isEmpty()) return
    FallenCard(Modifier.testTag("dictionary_word_forms")) {
        Text("Dạng từ", Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
        forms.forEach { form ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Text(form.label.replaceFirstChar { it.uppercase() }, Modifier.weight(1f), color = Muted, fontSize = 13.sp, lineHeight = 22.sp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(form.spelling, color = Ink, fontSize = 15.sp, lineHeight = 22.sp)
                    if (form.phonetic.isNotBlank()) Text(form.phonetic, color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable internal fun DictionaryUsageNotes(notes: List<String>, references: List<String>) {
    if (notes.isNotEmpty()) FallenCard(Modifier.testTag("dictionary_usage_notes")) {
        Text("Cách dùng", Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
        notes.forEach { Text(it, color = Ink, fontSize = 14.sp, lineHeight = 22.sp) }
    }
    if (references.isNotEmpty()) FallenCard {
        Text("Xem thêm", Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
        references.forEach { Text(it, color = Primary, fontSize = 14.sp, lineHeight = 22.sp) }
    }
}

@Composable internal fun DictionaryEnglishMeanings(senses: List<DictionarySense>) {
    DictionaryMeanings(senses, "Nghĩa tiếng Anh", "dictionary_english_sense")
}

@Composable
internal fun DictionarySupplements(sections: List<DictionarySupplement>) {
    sections.forEach { section ->
        FallenCard {
            Text(section.title, Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
            Text(section.text, color = Ink, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
