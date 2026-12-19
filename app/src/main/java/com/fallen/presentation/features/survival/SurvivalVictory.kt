package com.fallen.presentation.features.survival

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.port.SurvivalRepository

internal data class SurvivalVictoryAward(
    val rewards: SurvivalRewards?,
    val loading: Boolean,
    val failed: Boolean,
    val retry: () -> Unit,
)

@Composable
internal fun rememberVictoryAward(runId: String, store: SurvivalRepository): SurvivalVictoryAward {
    var rewards by remember(runId, store) { mutableStateOf<SurvivalRewards?>(null) }
    var loading by remember(runId, store) { mutableStateOf(true) }
    var failed by remember(runId, store) { mutableStateOf(false) }
    var retry by remember(runId, store) { mutableIntStateOf(0) }
    LaunchedEffect(runId, store, retry) {
        loading = true
        failed = false
        try {
            rewards = store.rewards(runId)
        } catch (_: LearningException) {
            failed = true
        } finally {
            loading = false
        }
    }
    return SurvivalVictoryAward(rewards, loading, failed) { retry++ }
}

@Composable
internal fun SurvivalVictoryBanner(
    compact: Boolean,
    entrance: () -> Float,
    modifier: Modifier = Modifier,
) {
    val gold = SurvivalBattleColors.Gold
    Row(
        modifier.widthIn(max = 350.dp).graphicsLayer {
            val progress = entrance().coerceIn(0f, 1f)
            alpha = progress
            translationY = -8.dp.toPx() * (1f - progress)
        }
            .background(Color(0xFF69432E), SurvivalKeyRim).border(1.dp, gold, SurvivalKeyRim).padding(4.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF3E3244), SurvivalBattleColors.Night)), SurvivalKeyFace)
            .border(1.dp, Color(0xFFAC7751), SurvivalKeyFace)
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 5.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(if (compact) 32.dp else 46.dp)
                .testTag("survival_result_victory")
                .semantics { contentDescription = "Huy hiệu chiến thắng" }
                .background(gold, SurvivalKeyRim).padding(3.dp)
                .background(Color(0xFF684329), SurvivalKeyFace)
                .border(1.dp, Color(0xFFFFE9A9), SurvivalKeyFace),
            contentAlignment = Alignment.Center,
        ) {
            SurvivalPixelMark(SurvivalPixelIcon.Laurel, Color(0xFFFFE9A9), Modifier.size(if (compact) 22.dp else 31.dp))
        }
        Column {
            Text(
                stringResource(R.string.chien_thang), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                color = gold, fontWeight = FontWeight.ExtraBold,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            )
            if (!compact) {
                Text(stringResource(R.string.da_ha_fire_worm), color = SurvivalBattleColors.Light, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
