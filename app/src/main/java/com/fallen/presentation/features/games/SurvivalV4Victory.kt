package com.fallen.presentation.features.games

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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import java.text.NumberFormat
import java.util.Locale

internal data class V4VictoryAward(
    val rewards: V4Rewards?,
    val loading: Boolean,
    val failed: Boolean,
    val retry: () -> Unit,
)

@Composable
internal fun rememberV4VictoryAward(runId: String, store: SurvivalV4Store): V4VictoryAward {
    var rewards by remember(runId, store) { mutableStateOf<V4Rewards?>(null) }
    var loading by remember(runId, store) { mutableStateOf(true) }
    var failed by remember(runId, store) { mutableStateOf(false) }
    var retry by remember(runId, store) { mutableIntStateOf(0) }
    LaunchedEffect(runId, store, retry) {
        loading = true
        failed = false
        try {
            rewards = store.summary(runId).rewards
        } catch (_: LearningException) {
            failed = true
        } finally {
            loading = false
        }
    }
    return V4VictoryAward(rewards, loading, failed) { retry++ }
}

@Composable
internal fun SurvivalV4VictoryBanner(
    xp: Int,
    compact: Boolean,
    entrance: () -> Float,
    modifier: Modifier = Modifier,
) {
    val gold = V4BattleColors.Gold
    Row(
        modifier.widthIn(max = 350.dp).graphicsLayer {
            val progress = entrance().coerceIn(0f, 1f)
            alpha = progress
            translationY = -8.dp.toPx() * (1f - progress)
        }
            .background(Color(0xFF69432E), V4KeyRim).border(1.dp, gold, V4KeyRim).padding(4.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF3E3244), V4BattleColors.Night)), V4KeyFace)
            .border(1.dp, Color(0xFFAC7751), V4KeyFace)
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 5.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(if (compact) 32.dp else 46.dp)
                .testTag("v4_result_victory")
                .semantics { contentDescription = "Huy hiệu chiến thắng" }
                .background(gold, V4KeyRim).padding(3.dp)
                .background(Color(0xFF684329), V4KeyFace)
                .border(1.dp, Color(0xFFFFE9A9), V4KeyFace),
            contentAlignment = Alignment.Center,
        ) {
            V4PixelMark(V4PixelIcon.Laurel, Color(0xFFFFE9A9), Modifier.size(if (compact) 22.dp else 31.dp))
        }
        Column {
            Text(
                "Chiến thắng", Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                color = gold, fontWeight = FontWeight.ExtraBold,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            )
            if (!compact) {
                Text("Đã hạ Fire Worm", color = V4BattleColors.Light, style = MaterialTheme.typography.labelMedium)
            }
            if (xp > 0) {
                val amount = remember(xp) { NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(xp) }
                Text("+$amount XP", color = gold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
