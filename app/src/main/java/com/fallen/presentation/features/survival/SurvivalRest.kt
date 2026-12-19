package com.fallen.presentation.features.survival

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.SurvivalRestChoice
import com.fallen.domain.model.SurvivalRun

@Composable
internal fun SurvivalRest(run: SurvivalRun, enabled: Boolean, pick: (SurvivalRestChoice) -> Unit) {
    val rewards = run.restRewards
    val maxTickets = rewards?.maxTickets ?: 2
    val canHeal = (rewards?.healedHp ?: run.heroMaxHp) > run.heroHp
    val canTakeTicket = (rewards?.ticketsAfter ?: maxTickets) > run.tokens
    val healing = when {
        !canHeal -> "HP đã đầy"
        rewards == null -> "Hồi một phần HP"
        else -> "Sau khi hồi · ${survivalPoints(run.heroHp)} → ${survivalPoints(rewards.healedHp)} HP"
    }
    val ticket = when {
        !canTakeTicket -> "Đã mang tối đa $maxTickets vé"
        rewards == null -> "Thêm một Vé Đổi"
        else -> "Sau khi nhận · ${run.tokens} → ${rewards.ticketsAfter} vé"
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.diem_nghi), Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall, color = SurvivalBattleColors.Gold,
            fontWeight = FontWeight.ExtraBold,
        )
        Text("Vé Đổi ${run.tokens}/$maxTickets", style = MaterialTheme.typography.labelLarge)
        RestReward("Hồi phục", healing, SurvivalPixelIcon.Heart, SurvivalBattleColors.Heart, enabled && canHeal) {
            pick(SurvivalRestChoice.HEAL)
        }
        RestReward("Nhận Vé Đổi", ticket, SurvivalPixelIcon.Ticket, SurvivalBattleColors.Gold, enabled && canTakeTicket) {
            pick(SurvivalRestChoice.TOKEN)
        }
        if (!canHeal && !canTakeTicket) {
            Button(
                onClick = { pick(SurvivalRestChoice.PASS) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                shape = CutCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SurvivalBattleColors.Gold),
            ) {
                Text(stringResource(R.string.tiep_tuc))
            }
        }
    }
}

@Composable
private fun RestReward(
    title: String,
    detail: String,
    icon: SurvivalPixelIcon,
    color: Color,
    enabled: Boolean,
    choose: () -> Unit,
) {
    val accent = if (enabled) color else SurvivalBattleColors.Edge
    Surface(
        onClick = choose, modifier = Modifier.fillMaxWidth(), enabled = enabled,
        shape = CutCornerShape(18.dp), color = Color.Transparent, contentColor = SurvivalBattleColors.Light,
    ) {
        Row(
            Modifier.survivalRewardFrame(accent).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SurvivalPixelMark(icon, accent, Modifier.size(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = SurvivalBattleColors.Quiet)
            }
        }
    }
}
