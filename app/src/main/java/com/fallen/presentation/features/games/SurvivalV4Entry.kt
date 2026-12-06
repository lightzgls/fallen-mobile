package com.fallen.presentation.features.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun SurvivalV4Entry(
    artwork: SurvivalV4Art,
    run: V4Run?,
    busy: Boolean,
    enabled: Boolean,
    back: () -> Unit,
    failure: @Composable () -> Unit,
    resume: () -> Unit,
    start: (V4Run?) -> Unit,
) {
    val ongoing = run?.status == V4Status.BATTLE || run?.status == V4Status.CHECKPOINT
    var restart by rememberSaveable { mutableStateOf(false) }
    SurvivalV4BattlePage(rememberScrollState(), busy, back) { arenaHeight, _ ->
        SurvivalV4Arena(
            V4Encounter(1, 1, "MUSHROOM", "FOREST"), artwork,
            modifier = Modifier.height(arenaHeight * .8f), battleLayout = true,
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("v4_entry"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            failure()
            if (run != null) {
                Text(
                    if (ongoing) "Ải ${run.encounter.stage} · Trận ${run.encounter.number}/12 · ${survivalV4Points(run.heroHp)} HP"
                    else if (run.status == V4Status.WON) "Đã hạ Fire Worm" else "${run.wins}/12 trận thắng",
                    style = MaterialTheme.typography.labelLarge,
                )
                Button(
                    onClick = resume, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().testTag("v4_entry_resume"),
                    shape = CutCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = V4BattleColors.Gold),
                ) { Text(if (ongoing) "Tiếp tục" else "Xem kết quả") }
                OutlinedButton(
                    onClick = { if (ongoing) restart = true else start(null) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().testTag("v4_start"),
                    shape = CutCornerShape(9.dp),
                ) { Text("Chơi mới") }
            } else {
                Button(
                    onClick = { start(null) }, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().testTag("v4_start"),
                    shape = CutCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = V4BattleColors.Gold),
                ) { Text("Chơi mới") }
            }
            Column(
                Modifier.fillMaxWidth().survivalV4RewardFrame(V4BattleColors.Edge).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Cách chơi", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
                Text("Chọn Tấn Công hoặc Đỡ Đòn theo ý định của quái, rồi trả lời câu hỏi từ vựng.", style = MaterialTheme.typography.bodyMedium)
                Text("Trả lời đúng để thi triển đòn và tích năng lượng. Đầy thanh sẽ tự tung Bão Từ.", style = MaterialTheme.typography.bodyMedium)
                Text("Chọn nâng cấp, hồi HP hoặc nhận Vé Đổi trên đường vượt 12 trận.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (restart && run != null && ongoing) {
            AlertDialog(
                onDismissRequest = { restart = false },
                title = { Text("Bắt đầu hành trình mới?") },
                text = { Text("Tiến độ của hành trình đang chơi sẽ được thay bằng một hành trình mới.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            restart = false
                            start(run)
                        },
                        modifier = Modifier.testTag("v4_confirm_restart"),
                        enabled = enabled,
                    ) { Text("Chơi mới") }
                },
                dismissButton = { TextButton(onClick = { restart = false }) { Text("Hủy") } },
            )
        }
    }
}
