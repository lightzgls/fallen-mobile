package com.fallen.presentation.features.dictionary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.WordForm
import com.fallen.domain.model.partOfSpeechLabel
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.FallenFont
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

internal val DictionaryFont = FallenFont

@Composable
internal fun DictionaryEntryHeading(
    spelling: String,
    saved: Boolean,
    tag: String,
    enabled: Boolean = !saved,
    onSave: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            spelling,
            Modifier.weight(1f),
            color = Ink,
            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Serif),
        )
        IconButton(
            onClick = onSave,
            enabled = enabled,
            modifier = Modifier
                .size(48.dp)
                .background(if (saved) Tint else White, MaterialTheme.shapes.medium)
                .border(1.dp, if (saved) Primary.copy(alpha = 0.35f) else Rule, MaterialTheme.shapes.medium)
                .testTag(tag)
                .semantics { contentDescription = if (saved) "Đã lưu" else "Lưu từ" },
        ) {
            SaveMark(saved)
        }
    }
}

@Composable
internal fun SaveMark(saved: Boolean, description: String? = null) {
    val reduced = LocalStudyPreferences.current.reduceMotion
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(saved) }
    LaunchedEffect(saved, reduced) {
        val animate = saved && !previous && !reduced
        previous = saved
        if (animate) {
            scale.animateTo(1.18f, tween(90))
            scale.animateTo(1f, tween(140))
        } else {
            scale.snapTo(1f)
        }
    }
    FallenIcon(
        if (saved) AppIcon.Saved else AppIcon.Bookmark,
        Modifier.size(22.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        description,
        tint = Primary,
    )
}

@Composable
internal fun DictionaryMeanings(
    senses: List<DictionarySense>,
    title: String = "Nghĩa của từ",
    tagPrefix: String = "dictionary_sense",
    headword: String = "",
) {
    if (senses.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeading(title)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            senses.forEachIndexed { index, sense ->
                key(index, sense) {
                    val newPosGroup = sense.label.isNotBlank() && (index == 0 || sense.label != senses[index - 1].label)
                    if (index > 0 && newPosGroup) {
                        HorizontalDivider(color = Rule)
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(top = if (index == 0) 0.dp else 4.dp).testTag("${tagPrefix}_$index"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (newPosGroup) {
                            Text(sense.label, color = Primary, style = MaterialTheme.typography.titleSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (senses.size > 1) {
                                Text(
                                    "${index + 1}.",
                                    Modifier.widthIn(min = 20.dp),
                                    color = Muted,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    sense.text,
                                    color = Ink,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                )
                                sense.englishGlosses.forEach {
                                    Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium)
                                }
                                sense.examples.forEach { example ->
                                    ContextExample(example, headword)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DictionaryRelatedTabs(
    selected: ConnectionType,
    available: Set<ConnectionType>,
    onSelect: (ConnectionType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeading("Từ liên quan")
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                ConnectionType.SYNONYM to "Đồng nghĩa",
                ConnectionType.ANTONYM to "Trái nghĩa",
                ConnectionType.COLLOCATION to "Cụm từ",
                ConnectionType.WORD_FAMILY to "Họ từ",
            ).filter { it.first in available }.forEach { (type, label) ->
                val active = type == selected
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(type) })
                        .testTag("relation_${type.name}"),
                    shape = MaterialTheme.shapes.small,
                    color = if (active) Tint else White,
                    border = BorderStroke(1.dp, if (active) Primary else Rule),
                ) {
                    Box(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (active) Primary else Muted,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** Related terms shown before "Xem thêm". */
private const val COLLAPSED_TERMS = 8

/** Synonyms, antonyms and word family; a kind without terms has no tab, and without any kind nothing shows. */
@Composable
internal fun LocalDictionaryRelated(
    related: Map<ConnectionType, List<DictionaryRelatedGroup>>,
    entryKey: String,
    onLookupTerm: ((String) -> Unit)? = null,
) {
    val available = remember(related) { related.filterValues { groups -> groups.any { it.text.isNotBlank() } }.keys }
    if (available.isEmpty()) return
    var selected by rememberSaveable(entryKey) { mutableStateOf(available.first()) }
    val active = selected.takeIf { it in available } ?: available.first()
    val groups = related[active].orEmpty().filter { it.text.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DictionaryRelatedTabs(active, available) { selected = it }
        groups.forEachIndexed { index, group ->
            var expanded by rememberSaveable(entryKey, active, index) { mutableStateOf(false) }
            val label = partOfSpeechLabel(group.label)
            if (label.isNotBlank()) {
                Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            // Only split plain comma-separated lists; preserve structured text as supplied.
            val entries = remember(group.text) {
                if ('\n' !in group.text && '(' !in group.text && ')' !in group.text && ',' in group.text) {
                    group.text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                } else {
                    listOf(group.text)
                }
            }
            val visible = if (expanded) entries else entries.take(COLLAPSED_TERMS)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visible.forEach { item ->
                    val lookupable = onLookupTerm != null && '\n' !in item && item.length <= 40
                    if (lookupable) {
                        Surface(
                            onClick = { onLookupTerm(item) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                            color = Tint,
                            border = BorderStroke(1.dp, Primary.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    item,
                                    color = Primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FallenIcon(AppIcon.Search, Modifier.size(14.dp), tint = Primary)
                            }
                        }
                    } else {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = SurfaceLow,
                            border = BorderStroke(1.dp, Rule),
                        ) {
                            Text(
                                item,
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                color = Ink,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = if (expanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (entries.size > COLLAPSED_TERMS || entries.any { it.length > 100 || '\n' in it }) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (expanded) "Thu gọn" else "Xem thêm", color = Primary)
                }
            }
        }
    }
}

@Composable
internal fun DictionaryWordForms(forms: List<WordForm>) {
    if (forms.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeading("Dạng từ")
        FallenCard(Modifier.testTag("dictionary_word_forms")) {
            forms.forEachIndexed { index, form ->
                if (index > 0) HorizontalDivider(color = Rule)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        form.label.replaceFirstChar { it.uppercase() },
                        Modifier.weight(1f),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(form.spelling, color = Ink, style = MaterialTheme.typography.bodyLarge)
                        if (form.phonetic.isNotBlank()) {
                            Text(form.phonetic, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DictionaryUsageNotes(
    notes: List<String>,
    references: List<String>,
    onLookupTerm: ((String) -> Unit)? = null,
) {
    if (notes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading("Cách dùng")
            FallenCard(Modifier.testTag("dictionary_usage_notes")) {
                notes.forEachIndexed { index, note ->
                    if (index > 0) HorizontalDivider(color = Rule)
                    Text(note, color = Ink, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    if (references.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading("Xem thêm")
            FallenCard(Modifier.testTag("dictionary_references")) {
                references.forEachIndexed { index, ref ->
                    if (index > 0) HorizontalDivider(color = Rule)
                    val lookupable = onLookupTerm != null && ref.isNotBlank()
                    if (lookupable) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button, onClickLabel = "Tra cứu $ref") { onLookupTerm(ref) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                ref,
                                Modifier.weight(1f),
                                color = Primary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            )
                            FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Primary)
                        }
                    } else {
                        Text(ref, color = Ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DictionaryEnglishMeanings(senses: List<DictionarySense>) {
    DictionaryMeanings(senses, "Nghĩa tiếng Anh", "dictionary_english_sense")
}
