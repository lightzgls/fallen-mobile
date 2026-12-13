package com.fallen.presentation.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fallen.presentation.components.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val calendarDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
internal fun ActivityCalendar(
    days: List<HeatmapDay>,
    active: LocalDate,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val months = remember(days) { days.sortedBy { it.date }.groupBy { YearMonth.from(it.date) } }
    val keys = months.keys.toList()
    var index by rememberSaveable(active, keys) {
        mutableIntStateOf(keys.indexOf(YearMonth.from(active)).takeIf { it >= 0 } ?: keys.lastIndex)
    }
    val month = keys[index]
    val entries = months.getValue(month)
    val fontScale = LocalDensity.current.fontScale
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(12.dp).widthIn(max = 480.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = Paper,
        ) {
            Column(Modifier.testTag("activity_calendar").padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ index-- }, enabled = index > 0, modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) {
                        Text("‹", Modifier.semantics { contentDescription = "Tháng trước" }, style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        "Tháng ${month.monthValue}/${month.year}",
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                    )
                    TextButton({ index++ }, enabled = index < keys.lastIndex, modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) {
                        Text("›", Modifier.semantics { contentDescription = "Tháng sau" }, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                key(month) {
                    BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        val grid = maxWidth >= 336.dp && fontScale <= 1.3f
                        LazyColumn {
                            if (grid) {
                                item {
                                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
                                            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                val offset = month.atDay(1).dayOfWeek.value - 1
                                val byNumber = entries.associateBy { it.date.dayOfMonth }
                                items((offset + month.lengthOfMonth() + 6) / 7) { week ->
                                    Row(Modifier.fillMaxWidth()) {
                                        repeat(7) { column ->
                                            val day = byNumber[week * 7 + column - offset + 1]
                                            if (day == null) Spacer(Modifier.weight(1f))
                                            else CalendarDay(day, active, true, Modifier.weight(1f), onSelect)
                                        }
                                    }
                                }
                            } else {
                                items(entries.reversed()) { CalendarDay(it, active, false, Modifier.fillMaxWidth(), onSelect) }
                            }
                        }
                    }
                }
                TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Đóng") }
            }
        }
    }
}

@Composable
private fun CalendarDay(day: HeatmapDay, active: LocalDate, grid: Boolean, modifier: Modifier, onSelect: (LocalDate) -> Unit) {
    val current = day.date == active
    val label = "${day.date.format(calendarDate)} · ${day.totalCount} hoạt động"
    val shape = MaterialTheme.shapes.small
    Box(
        modifier.heightIn(min = 48.dp).testTag("calendar_${day.date}")
            .clickable(role = Role.Button) { onSelect(day.date) }
            .semantics {
                selected = current
                contentDescription = label
            }
            .padding(2.dp)
            .background(if (day.totalCount > 0) Tint else Paper, shape)
            .then(if (current) Modifier.border(2.dp, Primary, shape) else Modifier)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (grid) day.date.dayOfMonth.toString() else label,
            color = if (day.totalCount > 0) Primary else Ink,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
