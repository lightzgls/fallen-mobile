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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.presentation.theme.FallenFont
import com.fallen.domain.model.ConnectionType
import com.fallen.presentation.components.*

internal val DictionaryFont = FallenFont

@Composable internal fun DictionaryEntryHeading(spelling: String, saved: Boolean, tag: String, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(spelling, Modifier.weight(1f), color = Ink, fontSize = 40.sp, lineHeight = 50.sp, fontWeight = FontWeight.Medium)
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onSave)
            .testTag(tag).semantics { contentDescription = if (saved) "Đã lưu" else "Lưu từ" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).border(1.dp, Rule, RoundedCornerShape(24.dp)).background(White, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Asset(if (saved) "50b0a.svg" else "48eb4.svg", Modifier.size(20.dp))
            }
        }
    }
}

@Composable internal fun DictionaryMeanings(senses: List<DictionarySense>) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nghĩa của từ", Modifier.weight(1f), color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
            Text("${senses.size} nghĩa", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
        senses.forEachIndexed { index, sense ->
            key(index, sense) {
                Column(Modifier.fillMaxWidth().testTag("dictionary_sense_$index"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)) {
                        Text(sense.label.replaceFirstChar { it.titlecase() }, color = Primary, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${index + 1}.", Modifier.width(20.dp), color = Muted, fontSize = 14.sp, lineHeight = 24.sp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(sense.text, color = Ink, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                            sense.examples.forEach { example ->
                                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(example.text, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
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

@Composable internal fun DictionaryRelatedTabs(selected: ConnectionType, onSelect: (ConnectionType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Từ liên quan", color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            listOf(
                ConnectionType.SYNONYM to "Đồng nghĩa",
                ConnectionType.ANTONYM to "Trái nghĩa",
                ConnectionType.COLLOCATION to "Cụm từ",
                ConnectionType.WORD_FAMILY to "Họ từ",
            ).forEach { (type, label) ->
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

@Composable internal fun DictionarySupplementCard(supplement: DictionarySupplement) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(supplement.title, color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(supplement.text, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
    }
}
