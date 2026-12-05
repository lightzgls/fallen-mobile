package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.presentation.components.SectionHeading

@Composable
internal fun SurvivalJourneyMap(journey: SurvivalJourney, selected: Int, enabled: Boolean, onStage: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    SectionHeading("Bản đồ ải")
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)) {
        Image(painterResource(R.drawable.survival_forest), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Color(0x4D14251C)))
        LazyRow(
            Modifier.fillMaxWidth().selectableGroup(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(journey.stages) { index ->
                val stage = index + 1
                val opened = stage <= journey.unlocked
                val current = stage == selected
                Surface(
                    modifier = Modifier.padding(top = if (stage % 2 == 0) 13.dp else 0.dp),
                    color = if (current) colors.primaryContainer else colors.surfaceContainer,
                    contentColor = if (current) colors.onPrimaryContainer else colors.onSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, if (current) colors.primary else colors.outlineVariant),
                ) {
                    Column(
                        Modifier.widthIn(min = 96.dp)
                            .selectable(current, enabled = opened && enabled, role = Role.RadioButton) { onStage(stage) }
                            .testTag("survival_stage_$stage")
                            .padding(horizontal = 13.dp, vertical = 10.dp),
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
}
