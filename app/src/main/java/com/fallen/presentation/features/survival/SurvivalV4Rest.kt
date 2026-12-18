package com.fallen.presentation.features.survival

import androidx.compose.ui.res.stringResource
import com.fallen.R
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.V4RestChoice
import com.fallen.domain.model.V4Run

@Composable
internal fun SurvivalV4Rest(run: V4Run, enabled: Boolean, pick: (V4RestChoice) -> Unit) {
    val rewards = run.restRewards
    val maxTickets = rewards?.maxTickets ?: 2
    val canHeal = (rewards?.healedHp ?: run.heroMaxHp) > run.heroHp
    val canTakeTicket = (rewards?.ticketsAfter ?: maxTickets) > run.tokens
    val healing = when {
        !canHeal -> "HP đã đầy"
        rewards == null -> "Hồi một phần HP"
        else -> "Sau khi hồi · ${survivalV4Points(run.heroHp)} → ${survivalV4Points(rewards.healedHp)} HP"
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
            style = MaterialTheme.typography.headlineSmall, color = V4BattleColors.Gold,
            fontWeight = FontWeight.ExtraBold,
        )
        Text("Vé Đổi ${run.tokens}/$maxTickets", style = MaterialTheme.typography.labelLarge)
        RestReward("Hồi phục", healing, V4PixelIcon.Heart, V4BattleColors.Heart, enabled && canHeal) {
            pick(V4RestChoice.HEAL)
        }
        RestReward("Nhận Vé Đổi", ticket, V4PixelIcon.Ticket, V4BattleColors.Gold, enabled && canTakeTicket) {
            pick(V4RestChoice.TOKEN)
        }
        if (!canHeal && !canTakeTicket) {
            Button(
                onClick = { pick(V4RestChoice.PASS) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                shape = CutCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(containerColor = V4BattleColors.Gold),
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
    icon: V4PixelIcon,
    color: Color,
    enabled: Boolean,
    choose: () -> Unit,
) {
    val accent = if (enabled) color else V4BattleColors.Edge
    Surface(
        onClick = choose, modifier = Modifier.fillMaxWidth(), enabled = enabled,
        shape = CutCornerShape(18.dp), color = Color.Transparent, contentColor = V4BattleColors.Light,
    ) {
        Row(
            Modifier.survivalV4RewardFrame(accent).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            V4PixelMark(icon, accent, Modifier.size(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = V4BattleColors.Quiet)
            }
        }
    }
}
