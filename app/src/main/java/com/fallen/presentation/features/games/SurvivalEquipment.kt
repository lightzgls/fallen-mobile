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
        SurvivalSkill.FIRE -> "Từ 3 câu đúng liên tiếp, gây 40 sát thương khi đối thủ còn ít nhất 40 HP."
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
    if (combat.rulesVersion != null) {
        val raisesShield = selected == SurvivalCommand.GUARD
        val blocks = raisesShield || combat.shieldTurns > 0 || selected == SurvivalCommand.SKILL && kit?.skill == SurvivalSkill.GUARD
        val onSuccess = when {
            raisesShield -> "Gây ${game.baseDamage} HP và dựng khiên cho lượt sau."
            selected == SurvivalCommand.SKILL && kit?.skill == SurvivalSkill.FIRE -> if (combat.absorbsBonus) {
                "Gây ${game.baseDamage} HP. Khiên rêu chặn phần sát thương cộng thêm."
            } else "Gây tối đa ${game.baseDamage * 2} HP."
            selected == SurvivalCommand.SKILL && kit?.skill == SurvivalSkill.MEND -> "Gây ${game.baseDamage} HP và hồi 1 tim nếu đang thiếu."
            selected == SurvivalCommand.SKILL && kit?.skill == SurvivalSkill.GUARD -> "Gây ${game.baseDamage} HP."
            else -> "Gây ${game.baseDamage} HP và nạp năng lượng."
        }
        val onMiss = when {
            combat.heartThreat == 0 -> "Quái giữ khiên."
            blocks -> "Khiên chặn phản công."
            combat.energyThreat > 0 -> "Quái có thể trừ ${combat.heartThreat} tim và ${combat.energyThreat} năng lượng."
            else -> "Quái phản công, trừ ${combat.heartThreat} tim."
        }
        Text(
            "Đúng · $onSuccess\nSai · $onMiss",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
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
internal fun SurvivalLoot(kit: SurvivalKit) {
    if (kit.earnedLeaves == 0 && kit.leaves == 0) return
    FallenCard(color = MaterialTheme.colorScheme.secondaryContainer) {
        if (kit.earnedLeaves > 0) {
            Text("Chiến lợi phẩm", style = MaterialTheme.typography.titleMedium)
            Text("+${kit.earnedLeaves} Lá hồi sức", style = MaterialTheme.typography.titleLarge)
            if (kit.earnedLeaves > 1) Text("Thêm 1 lá nhờ chuỗi 3 câu đúng khi đấu Boss.")
        }
        Text("Túi có ${kit.leaves} Lá hồi sức.", style = MaterialTheme.typography.bodyMedium)
    }
}
