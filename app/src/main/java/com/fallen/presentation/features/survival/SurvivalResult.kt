package com.fallen.presentation.features.survival

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.theme.LocalStudyPreferences
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

@Composable
internal fun SurvivalJourneyProgress(run: SurvivalRun) {
    val colors = MaterialTheme.colorScheme
    if (run.mode == SurvivalMode.ENDLESS) {
        if (run.status == SurvivalStatus.LOST) {
            Text(run.scoreLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        } else {
            SurvivalBattlePath(run)
        }
        return
    }
    val position = run.positionLabel
    val score = run.scoreLabel
    val ended = run.status == SurvivalStatus.WON || run.status == SurvivalStatus.LOST
    val label = when {
        ended -> score
        run.rest -> "Tiếp theo · $position"
        else -> position
    }
    Column(
        Modifier.fillMaxWidth().testTag("survival_journey_progress").semantics(mergeDescendants = true) {
            stateDescription = if (ended) "Kết thúc tại $position" else score
        },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { stage ->
                Row(
                    Modifier.weight(1f).height(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { offset ->
                        val number = stage * 3 + offset + 1
                        val won = number <= run.wins
                        val current = number == run.encounter.number
                        val color = when {
                            won -> colors.primary
                            current && run.status == SurvivalStatus.LOST -> colors.error
                            current -> colors.tertiary
                            else -> colors.outlineVariant
                        }
                        Box(Modifier.weight(1f).height(if (won || current) 8.dp else 3.dp)
                            .background(color, RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SurvivalCheckpointVitals(run: SurvivalRun) {
    Row(
        Modifier.fillMaxWidth().testTag("survival_checkpoint_vitals").semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SurvivalHealthReadout("survival_checkpoint_hp", { run.heroHp }, run.heroMaxHp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Năng lượng ${run.energy}/${run.maxEnergy}", style = MaterialTheme.typography.labelLarge)
            SurvivalEnergyTrack(run.energy, run.maxEnergy, Modifier.fillMaxWidth().testTag("survival_checkpoint_energy"))
        }
    }
}

@Composable
internal fun SurvivalResult(
    run: SurvivalRun,
    enabled: Boolean,
    animateEntry: Boolean,
    victoryAward: SurvivalVictoryAward? = null,
    restart: () -> Unit,
) {
    val won = run.status == SurvivalStatus.WON
    val accent = if (won) SurvivalBattleColors.Gold else SurvivalBattleColors.Heart
    val accuracy = if (run.answers == 0) 0 else (100.0 * run.correct / run.answers).roundToInt()
    var showUpgrades by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Animatable(if (animateEntry) 0f else 1f) }
    val entranceMs = LocalStudyPreferences.current.effectiveSurvivalMotion.duration(200f)

    LaunchedEffect(entrance) {
        if (entrance.value < 1f) {
            withContext(BattlePace) { entrance.animateTo(1f, tween(entranceMs, easing = FastOutSlowInEasing)) }
        }
    }
    Column(
        Modifier.fillMaxWidth().testTag("survival_result_overview").survivalRewardFrame(accent).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!won) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).graphicsLayer {
                        val progress = entrance.value
                        scaleX = .7f + .3f * progress
                        scaleY = scaleX
                        alpha = .4f + .6f * progress
                        translationY = -6.dp.toPx() * (1f - progress)
                    }.testTag("survival_result_defeat").survivalRewardFrame(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    SurvivalPixelMark(SurvivalPixelIcon.Heart, accent, Modifier.size(24.dp))
                }
                Text(
                    stringResource(R.string.that_bai), Modifier.weight(1f).semantics { heading() },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text("Dừng tại ${run.encounter.enemyName()}", style = MaterialTheme.typography.titleMedium)
        }
        SurvivalJourneyProgress(run)
        Text("${run.correct}/${run.answers} câu trả lời đúng · $accuracy% chính xác")
        run.endlessResult?.let { result ->
            Row(
                Modifier.fillMaxWidth().survivalRewardFrame(SurvivalBattleColors.Gold).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SurvivalPixelMark(SurvivalPixelIcon.Laurel, SurvivalBattleColors.Gold, Modifier.size(28.dp))
                Column {
                    if (result.newRecord) {
                        Text(stringResource(R.string.ky_luc_moi), color = SurvivalBattleColors.Gold, fontWeight = FontWeight.Bold)
                    }
                    Text("Kỷ lục cá nhân · ${result.record} trận")
                }
            }
        }
        if (victoryAward != null) {
            if (victoryAward.rewards?.firstBossDefeated == true) {
                Text(stringResource(R.string.thanh_tich_lan_dau_ha_fire), color = accent, style = MaterialTheme.typography.labelLarge)
            }
            when {
                victoryAward.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                victoryAward.failed -> ErrorText("Chưa tải được phần thưởng.", victoryAward.retry)
            }
        }
    }

    val keyColors = if (enabled) SurvivalAttackKeyColors else SurvivalDisabledKeyColors
    SurvivalPixelKey(
        Modifier.testTag("survival_result_restart"), keyColors, enabled, 56.dp,
        PaddingValues(horizontal = 14.dp, vertical = 10.dp), Arrangement.Center, restart,
    ) {
        Text(stringResource(R.string.choi_moi), color = keyColors.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (run.mode == SurvivalMode.JOURNEY && run.upgrades.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().survivalRewardFrame(SurvivalBattleColors.Edge).padding(horizontal = 10.dp)) {
            TextButton(onClick = { showUpgrades = !showUpgrades }) {
                Text(if (showUpgrades) "Ẩn nâng cấp" else "Nâng cấp đã chọn")
            }
            if (showUpgrades) {
                for (upgrade in run.upgrades) {
                    Text(
                        "${upgrade.title} · Cấp ${upgrade.level}",
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
