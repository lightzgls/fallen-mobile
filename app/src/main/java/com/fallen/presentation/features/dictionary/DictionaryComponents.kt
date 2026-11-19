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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nghĩa của từ", Modifier.weight(1f), color = Ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
            Text("${senses.size} nghĩa", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
        senses.forEachIndexed { index, sense ->
            key(index, sense) {
                Column(Modifier.fillMaxWidth().border(1.dp, Rule, RoundedCornerShape(12.dp)).background(White, RoundedCornerShape(12.dp))
                    .padding(16.dp).testTag("dictionary_sense_$index"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(listOf((index + 1).toString().padStart(2, '0'), sense.label.replaceFirstChar { it.titlecase() }).filter(String::isNotBlank).joinToString(" · "), color = Ink, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                    Text(sense.text, color = Ink, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                    if (sense.examples.isNotEmpty()) DisclosureSection(if (sense.examples.size == 1) "Ví dụ" else "Ví dụ (${sense.examples.size})", Modifier.testTag("dictionary_examples_$index")) {
                        sense.examples.forEach { example ->
                            Text(example.text, color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
                            if (example.translation.isNotBlank()) Text(example.translation, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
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
                Triple(ConnectionType.SYNONYM, "Đồng nghĩa", "d4149.svg"),
                Triple(ConnectionType.ANTONYM, "Trái nghĩa", "11597.svg"),
                Triple(ConnectionType.COLLOCATION, "Cụm từ", "8c851.svg"),
                Triple(ConnectionType.WORD_FAMILY, "Họ từ", "9a108.svg"),
            ).forEach { (type, label, icon) ->
                val active = type == selected
                Column(Modifier.weight(1f).height(48.dp)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(type) })
                    .testTag("relation_${type.name}")) {
                    Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                        Asset(icon, Modifier.size(16.dp).alpha(if (active) 1f else 0.65f))
                        Text(label, color = if (active) Primary else Ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (active) Primary else Rule))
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
            Text(group.text, Modifier.fillMaxWidth().border(1.dp, Rule, RoundedCornerShape(12.dp))
                .background(White, RoundedCornerShape(12.dp)).padding(12.dp), color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

@Composable internal fun DictionarySupplementCard(supplement: DictionarySupplement) {
    var expanded by remember(supplement) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().border(1.dp, Rule, RoundedCornerShape(12.dp)).background(White, RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(supplement.title, Modifier.weight(1f), color = Ink, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(if (expanded) "Thu gọn" else "Xem thêm", color = Primary, fontSize = 12.sp)
        }
        if (expanded) Text(supplement.text, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), color = Ink, fontSize = 14.sp, lineHeight = 22.sp)
    }
}
