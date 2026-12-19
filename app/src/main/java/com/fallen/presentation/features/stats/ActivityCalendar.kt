package com.fallen.presentation.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.HeatmapDay
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.White
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val calendarDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
internal fun ActivityCalendar(
    days: List<HeatmapDay>,
    active: LocalDate,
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
    Surface(shape = MaterialTheme.shapes.large, color = White) {
        Column(Modifier.testTag("activity_calendar").padding(horizontal = 6.dp, vertical = 10.dp)) {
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
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val grid = maxWidth >= 300.dp && fontScale <= 1.3f
                Column {
                    if (grid) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
                                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        val offset = month.atDay(1).dayOfWeek.value - 1
                        val byNumber = entries.associateBy { it.date.dayOfMonth }
                        repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
                            Row(Modifier.fillMaxWidth()) {
                                repeat(7) { column ->
                                    val number = week * 7 + column - offset + 1
                                    val day = byNumber[number]
                                    if (day != null) {
                                        CalendarDay(day, active, true, Modifier.weight(1f), onSelect)
                                    } else {
                                        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                                            if (number in 1..month.lengthOfMonth()) Text(number.toString(), color = Muted.copy(alpha = 0.55f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        entries.asReversed().forEach { CalendarDay(it, active, false, Modifier.fillMaxWidth(), onSelect) }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Ít", color = Muted)
                repeat(5) { Spacer(Modifier.size(18.dp).background(heatmapColor(it), MaterialTheme.shapes.extraSmall)) }
                Text(stringResource(R.string.nhieu), color = Muted)
            }
        }
    }
}

@Composable
private fun CalendarDay(day: HeatmapDay, active: LocalDate, grid: Boolean, modifier: Modifier, onSelect: (LocalDate) -> Unit) {
    val level = ((day.totalCount + 4) / 5).coerceIn(0, 4)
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
            .background(heatmapColor(level), shape)
            .then(if (current) Modifier.border(2.dp, androidx.compose.ui.graphics.Color(0xFFE9A12C), shape) else Modifier)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (grid) day.date.dayOfMonth.toString() else label,
            color = if (level >= 3) MaterialTheme.colorScheme.onPrimary else Ink,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
