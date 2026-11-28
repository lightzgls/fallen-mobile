package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.SectionHeading

@Composable
internal fun SurvivalJourneyMap(journey: SurvivalJourney, selected: Int, enabled: Boolean, onStage: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    SectionHeading("Bản đồ ải")
    LazyRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(journey.stages) { index ->
            val stage = index + 1
            val opened = stage <= journey.unlocked
            val current = stage == selected
            Surface(
                color = if (current) colors.primaryContainer else colors.surfaceContainer,
                contentColor = if (current) colors.onPrimaryContainer else colors.onSurface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, if (current) colors.primary else colors.outlineVariant),
            ) {
                Column(
                    Modifier.widthIn(min = 96.dp)
                        .selectable(current, enabled = opened && enabled, role = Role.RadioButton) { onStage(stage) }
                        .testTag("survival_stage_$stage")
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("Ải $stage", style = styles.titleMedium)
                    Text(
                        when {
                            stage < journey.unlocked -> "Đã vượt qua"
                            opened -> "Đã mở"
                            else -> "Chưa mở"
                        },
                        color = colors.onSurfaceVariant,
                        style = styles.labelMedium,
                    )
                }
            }
        }
    }
}
