package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.FallenCard

internal val SurvivalSkill.title: String
    get() = when (this) {
        SurvivalSkill.BASIC -> "Đòn thường"
        SurvivalSkill.FIRE -> "Ấn lửa"
        SurvivalSkill.GUARD -> "Khiên rêu"
        SurvivalSkill.MEND -> "Hồi sức"
    }

private val SurvivalSkill.effect: String
    get() = when (this) {
        SurvivalSkill.BASIC -> "20 sát thương cho mỗi câu đúng."
        SurvivalSkill.FIRE -> "Gây tối đa 40 sát thương. Chủ động dùng Ấn lửa để phá khiên rêu."
        SurvivalSkill.GUARD -> "Chặn lần mất tim đầu tiên."
        SurvivalSkill.MEND -> "Từ 3 câu đúng liên tiếp, hồi 1 tim nếu đang thiếu."
    }

@Composable
internal fun SurvivalSkillPicker(
    selected: SurvivalSkill,
    onDismiss: () -> Unit,
    onSelect: (SurvivalSkill) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val contentHeight = (LocalWindowInfo.current.containerDpSize.height * .62f).coerceAtMost(475.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn kỹ năng") },
        text = {
            Column(
                Modifier.heightIn(max = contentHeight).verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Kỹ năng tự kích hoạt một lần mỗi ải. Bạn cũng có thể tung kỹ năng bằng năng lượng.")
                SurvivalSkill.entries.forEach { skill ->
                    val active = skill == selected
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) colors.primaryContainer else colors.surface,
                        border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(active, role = Role.RadioButton, onClick = { onSelect(skill) })
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(skill.title, style = MaterialTheme.typography.titleMedium)
                                Text(skill.effect, style = MaterialTheme.typography.bodyMedium)
                            }
                            RadioButton(active, onClick = null)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}

@Composable
internal fun SurvivalCommands(
    game: SurvivalSession,
    selected: SurvivalCommand,
    enabled: Boolean,
    onSelect: (SurvivalCommand) -> Unit,
) {
    val combat = game.combat ?: return
    val kit = game.kit
    val controls = buildList {
        add(SurvivalCommand.ATTACK to "Tấn công")
        add(SurvivalCommand.GUARD to "Đỡ đòn · ${combat.guardCost}")
        if (kit != null && kit.skill != SurvivalSkill.BASIC) {
            val cost = if (combat.cooldown > 0) "${combat.cooldown} lượt" else "${combat.skillCost}"
            add(SurvivalCommand.SKILL to "${kit.skill.title} · $cost")
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        controls.forEach { (command, label) ->
            FilterChip(
                selected = command == selected,
                onClick = { onSelect(command) },
                label = { Text(label) },
                enabled = enabled && combat.allows(command, kit),
                modifier = Modifier.heightIn(min = 48.dp).testTag("survival_command_${command.name.lowercase()}"),
            )
        }
    }
    val forecasts = combat.forecasts
    if (forecasts != null) {
        forecasts[selected]?.let { ServerForecast(combat, it) }
    } else if (combat.rulesVersion != null) {
        CommandForecast(game, combat, kit, selected)
    }
}

@Composable
private fun ServerForecast(combat: SurvivalCombat, forecast: SurvivalForecast) {
    val onSuccess = buildList {
        add("${forecast.damage} sát thương")
        if (forecast.shieldBroken) add("phá khiên rêu")
        if (forecast.shieldRaised) add("dựng khiên")
        if (forecast.healthGained > 0) add("+${forecast.healthGained} tim")
        if (forecast.energyGained > 0) add("+${forecast.energyGained} năng lượng")
    }.joinToString(" · ")
    val onMiss = when {
        forecast.blocked && combat.energyThreat > 0 -> "Chặn phản công và hút năng lượng"
        forecast.blocked -> "Chặn phản công"
        forecast.energyLost > 0 -> "−${forecast.healthLost} tim · −${forecast.energyLost} năng lượng"
        forecast.healthLost > 0 -> "Phản công · −${forecast.healthLost} tim"
        forecast.relaxedSave -> "Giữ 1 tim · Chế độ thư giãn"
        else -> "Quái giữ khiên"
    }
    val advice = when (combat.intent) {
        SurvivalIntent.WARD -> "Khiên rêu giảm sát thương. Ấn lửa phá khiên."
        SurvivalIntent.FRENZY -> "Đỡ đòn bảo vệ tim và năng lượng."
        SurvivalIntent.CHARGE -> "Đỡ đòn khắc chế cú húc."
        else -> null
    }
    ForecastText(onSuccess, onMiss, advice)
}

@Composable
private fun CommandForecast(game: SurvivalSession, combat: SurvivalCombat, kit: SurvivalKit?, selected: SurvivalCommand) {
    val guard = selected == SurvivalCommand.GUARD
    val activeSkill = kit?.skill?.takeIf { selected == SurvivalCommand.SKILL }
    val passive = kit?.skill?.takeUnless { kit.skillUsed }
    val covered = guard || combat.shieldTurns > 0 || activeSkill == SurvivalSkill.GUARD || passive == SurvivalSkill.GUARD
    val cost = when (selected) {
        SurvivalCommand.ATTACK -> 0
        SurvivalCommand.GUARD -> combat.guardCost
        SurvivalCommand.SKILL -> combat.skillCost
    }
    val energyAtRisk = minOf(combat.energyThreat, (combat.energy - cost).coerceAtLeast(0))
    val combo = game.streak + 1
    val passiveFire = activeSkill == null && passive == SurvivalSkill.FIRE && combo >= 3 && game.enemyHealth >= game.baseDamage * 2
    val fire = (activeSkill == SurvivalSkill.FIRE || passiveFire) && !combat.absorbsBonus
    val attack = "${minOf(game.baseDamage * if (fire) 2 else 1, game.enemyHealth)} sát thương"
    val charge = minOf(combat.maxEnergy - combat.energy, if (combo % 3 == 0) 2 else 1)
    val onSuccess = when {
        guard -> "$attack · dựng khiên lượt sau"
        activeSkill == SurvivalSkill.FIRE && combat.absorbsBonus && game.enemyHealth >= game.baseDamage * 2 ->
            "$attack · khiên rêu chặn phần Ấn lửa"
        activeSkill == SurvivalSkill.MEND && game.health < game.maxHealth -> "$attack · hồi 1 tim"
        selected == SurvivalCommand.ATTACK && charge > 0 -> "$attack · +$charge năng lượng"
        else -> attack
    }
    val onMiss = when {
        combat.heartThreat == 0 -> "Quái giữ khiên"
        covered && energyAtRisk > 0 -> "Chặn mất tim và hút năng lượng"
        covered -> "Chặn phản công"
        energyAtRisk > 0 -> "−${combat.heartThreat} tim · −$energyAtRisk năng lượng"
        else -> "Phản công · −${combat.heartThreat} tim"
    }
    val advice = when {
        combat.absorbsBonus -> "Khiên rêu đang mở. Đòn thường giúp giữ năng lượng."
        combat.energyThreat > 0 && !covered && combat.allows(SurvivalCommand.GUARD, kit) ->
            "Đòn nguy hiểm. Đỡ đòn ngăn mất tim và hút năng lượng."
        else -> null
    }
    ForecastText(onSuccess, onMiss, advice)
}

@Composable
private fun ForecastText(onSuccess: String, onMiss: String, advice: String?) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        advice?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.labelMedium) }
        Text("Đúng · $onSuccess", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text("Sai · $onMiss", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun SurvivalFirstTurn(dismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Chọn đáp án để ra đòn. Đòn thường đúng sẽ nạp năng lượng.",
            Modifier.weight(1f), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = dismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Đã hiểu") }
    }
}

@Composable
internal fun SurvivalCombatKit(game: SurvivalSession, enabled: Boolean, useLeaf: () -> Unit) {
    val kit = game.kit ?: return
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val skill = if (kit.skill == SurvivalSkill.BASIC) kit.skill.title
            else "${kit.skill.title} · ${if (kit.skillUsed) "Đã dùng" else "Sẵn sàng"}"
        Text(skill, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        if (kit.leafUsed) {
            Text("Đã dùng lá", style = MaterialTheme.typography.labelMedium)
        } else if (kit.leaves > 0) {
            TextButton(onClick = useLeaf, enabled = enabled && game.health < game.maxHealth, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Dùng lá +1 tim (${kit.leaves})")
            }
        }
    }
}

@Composable
internal fun SurvivalLoot(kit: SurvivalKit, bonus: SurvivalBossBonus?, modifier: Modifier) {
    if (kit.earnedLeaves == 0 && kit.leaves == 0) return
    FallenCard(modifier, color = MaterialTheme.colorScheme.secondaryContainer) {
        if (kit.earnedLeaves > 0) {
            Text("Chiến lợi phẩm", style = MaterialTheme.typography.titleMedium)
            Text("+${kit.earnedLeaves} Lá hồi sức", style = MaterialTheme.typography.titleLarge)
            if (bonus != null && bonus.rewardLeaves > 0) {
                if (bonus.earned) Text("Thưởng Boss · +${bonus.rewardXp} XP và ${bonus.rewardLeaves} Lá hồi sức.")
                else Text("Thưởng Boss chưa đạt · Cần ${bonus.target} câu đúng liên tiếp.")
            }
        }
        Text("Túi có ${kit.leaves} Lá hồi sức.", style = MaterialTheme.typography.bodyMedium)
    }
}
