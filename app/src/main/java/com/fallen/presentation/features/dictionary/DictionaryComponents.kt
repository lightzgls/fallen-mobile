package com.fallen.presentation.features.dictionary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.theme.FallenFont
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.WordForm
import com.fallen.presentation.components.*

internal val DictionaryFont = FallenFont

@Composable internal fun DictionaryEntryHeading(spelling: String, saved: Boolean, tag: String, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(spelling, Modifier.weight(1f), color = Ink, fontFamily = FontFamily.Serif, fontSize = 38.sp, lineHeight = 46.sp)
        IconButton(onClick = onSave, modifier = Modifier.size(48.dp).background(Tint, RoundedCornerShape(16.dp))
            .testTag(tag).semantics { contentDescription = if (saved) "Đã lưu" else "Lưu từ" }) {
            FallenIcon(if (saved) AppIcon.Saved else AppIcon.Bookmark, tint = Primary)
        }
    }
}

@Composable internal fun DictionaryMeanings(senses: List<DictionarySense>, title: String = "Nghĩa của từ", tagPrefix: String = "dictionary_sense") {
    if (senses.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(title, color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
      FallenCard {
        senses.forEachIndexed { index, sense ->
            key(index, sense) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("${tagPrefix}_$index"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)) {
                        Text(sense.label.uppercase(), color = Primary, fontSize = 11.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (senses.size > 1) Text("${index + 1}.", Modifier.width(20.dp), color = Muted, fontSize = 14.sp, lineHeight = 24.sp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(sense.text, color = Ink, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                            sense.englishGlosses.forEach { Text(it, color = Muted, fontSize = 14.sp, lineHeight = 22.sp) }
                            sense.examples.forEach { example ->
                                Column(Modifier.fillMaxWidth().padding(top = 4.dp).background(Paper, RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (example.text.isNotBlank()) Text(example.text, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
                                    if (example.translation.isNotBlank()) Text(example.translation, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
      }
    }
}

@Composable internal fun DictionaryRelatedTabs(selected: ConnectionType, available: Set<ConnectionType> = ConnectionType.entries.toSet(), onSelect: (ConnectionType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Từ liên quan", color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            listOf(
                ConnectionType.SYNONYM to "Đồng nghĩa",
                ConnectionType.ANTONYM to "Trái nghĩa",
                ConnectionType.COLLOCATION to "Cụm từ",
                ConnectionType.WORD_FAMILY to "Họ từ",
            ).filter { it.first in available }.forEach { (type, label) ->
                val active = type == selected
                Column(Modifier.weight(1f).heightIn(min = 48.dp)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(type) })
                    .testTag("relation_${type.name}")) {
                    Text(label, Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center,
                        color = if (active) Primary else Muted, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) Primary else Rule))
                }
            }
        }
    }
}

@Composable internal fun LocalDictionaryRelated(related: Map<ConnectionType, List<DictionaryRelatedGroup>>, entryKey: String) {
    val available = remember(related) { related.filterValues { groups -> groups.any { it.text.isNotBlank() } }.keys }
    if (available.isEmpty()) return
    var selected by androidx.compose.runtime.saveable.rememberSaveable(entryKey) { mutableStateOf(available.first()) }
    val active = selected.takeIf { it in available } ?: available.first()
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(entryKey, active) { mutableStateOf(false) }
    val groups = related[active].orEmpty().filter { it.text.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DictionaryRelatedTabs(active, available) { selected = it }
        groups.forEach { group ->
            if (group.label.isNotBlank()) Text(group.label, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            // Only split plain comma-separated lists; preserve structured text as supplied.
            val entries = remember(group.text) { if ('\n' !in group.text && '(' !in group.text && ')' !in group.text && ',' in group.text) group.text.split(',').map { it.trim() }.filter { it.isNotEmpty() } else listOf(group.text) }
            val visible = if (expanded) entries else entries.take(3)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visible.forEach { item -> Text(item, Modifier.background(Tint, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp), color = Primary, fontSize = 13.sp, lineHeight = 20.sp, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
            if (entries.size > 3 || entries.any { it.length > 100 || '\n' in it }) androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Thu gọn" else "Xem thêm", color = Primary) }
        }
    }
}

@Composable internal fun DictionaryWordForms(forms: List<WordForm>) {
    if (forms.isEmpty()) return
    FallenCard(Modifier.testTag("dictionary_word_forms")) {
        Text("Dạng từ", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
        Text("Cách dùng", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        notes.forEach { Text(it, color = Ink, fontSize = 14.sp, lineHeight = 22.sp) }
    }
    if (references.isNotEmpty()) FallenCard {
        Text("Xem thêm", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        references.forEach { Text(it, color = Primary, fontSize = 14.sp, lineHeight = 22.sp) }
    }
}

@Composable internal fun DictionaryEnglishMeanings(senses: List<DictionarySense>) {
    DictionaryMeanings(senses, "Nghĩa tiếng Anh", "dictionary_english_sense")
}
