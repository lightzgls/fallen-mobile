package com.fallen.presentation.features.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class EntryArt(val forest: ImageBitmap, val title: BitmapPainter, val wizard: ImageBitmap)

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
    val ongoing = run != null && (run.status == V4Status.BATTLE || run.status == V4Status.CHECKPOINT)
    var restart by rememberSaveable { mutableStateOf(false) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    val art by produceState<EntryArt?>(null, artwork) {
        value = withContext(Dispatchers.IO) {
            EntryArt(
                artwork.load("entry_forest"),
                BitmapPainter(artwork.load("entry_title"), filterQuality = FilterQuality.None),
                artwork.load("wizard_hit"),
            )
        }
    }
    SurvivalV4Theme {
        Box(Modifier.fillMaxSize().background(V4BattleColors.Night).testTag("v4_entry")) {
            art?.let { SurvivalV4EntryScene(it) }
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                val titleWidth = minOf(maxWidth * .68f, maxHeight * .45f, 340.dp)
                val viewport = maxHeight
                Column(
                    Modifier.widthIn(max = 460.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).heightIn(min = viewport)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        V4IconButton(AppIcon.Back, "Quay lại", back, modifier = Modifier.align(Alignment.Start))
                        Box(
                            Modifier.padding(top = 18.dp, bottom = 24.dp)
                                .width(titleWidth).height(titleWidth * .56f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val title = art?.title
                            if (title != null) {
                                Image(title, "Sinh tồn từ vựng", Modifier.fillMaxSize().semantics { heading() })
                            } else {
                                Text(
                                    "Sinh tồn từ vựng", Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth(.94f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        failure()
                        if (ongoing) {
                            Text(
                                "Ải ${run.encounter.stage} · Trận ${run.encounter.number}/12 · ${survivalV4Points(run.heroHp)} HP",
                                Modifier.background(V4BattleColors.Night, CutCornerShape(7.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                            EntryButton("Tiếp tục", "v4_entry_resume", primary = true, enabled = enabled, onClick = resume)
                        }
                        EntryButton("Chơi mới", "v4_start", primary = !ongoing, enabled = enabled) {
                            if (ongoing) restart = true else start(null)
                        }
                        EntryButton("Hướng dẫn", "v4_entry_guide", icon = AppIcon.Library) { guideOpen = true }
                        if (run != null && !ongoing) {
                            EntryButton("Xem kết quả", "v4_entry_resume", enabled = enabled, onClick = resume)
                        }
                        if (busy) {
                            LinearProgressIndicator(
                                Modifier.fillMaxWidth().height(2.dp), trackColor = V4BattleColors.Track,
                            )
                        }
                    }
                }
            }
        }
        if (guideOpen) {
            SurvivalV4Guide { guideOpen = false }
        }
        if (restart && ongoing) {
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

@Composable
private fun SurvivalV4EntryScene(art: EntryArt) {
    val shade = Brush.verticalGradient(
        0f to V4BattleColors.Night.copy(alpha = .08f),
        .66f to V4BattleColors.Night.copy(alpha = 0f),
        1f to V4BattleColors.Night.copy(alpha = .70f),
    )
    Canvas(Modifier.fillMaxSize()) {
        val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
        val crop = arenaCrop(art.forest, destination, verticalBias = .35f)
        drawImage(art.forest, crop.topLeft, crop.size, dstSize = destination, filterQuality = FilterQuality.None)
        val feetX = size.width * ((art.forest.width * .34f - crop.left) / crop.width).coerceIn(.18f, .44f)
        val feetY = size.height * ((art.forest.height * .665f - crop.top) / crop.height).coerceIn(.46f, .72f)
        val wizardHeight = minOf(size.width * .39f, size.height * .20f, 190.dp.toPx())
        val wizardWidth = wizardHeight * 54f / 86f
        drawImage(
            art.wizard, IntOffset(82, 55), IntSize(54, 86),
            dstOffset = IntOffset((feetX - wizardWidth / 2).roundToInt(), (feetY - wizardHeight).roundToInt()),
            dstSize = IntSize(wizardWidth.roundToInt(), wizardHeight.roundToInt()),
            filterQuality = FilterQuality.None,
        )
        drawRect(shade)
    }
}

@Composable
private fun EntryButton(
    label: String,
    tag: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: AppIcon? = null,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag(tag),
        shape = CutCornerShape(10.dp),
        border = BorderStroke(1.5.dp, if (primary && enabled) V4BattleColors.Gold else V4BattleColors.Edge),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) V4BattleColors.Gold else V4BattleColors.Night,
            contentColor = if (primary) V4BattleColors.Ink else V4BattleColors.Light,
            disabledContainerColor = V4BattleColors.Night,
            disabledContentColor = V4BattleColors.Quiet,
        ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) FallenIcon(icon, Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SurvivalV4Guide(close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        shape = CutCornerShape(14.dp),
        containerColor = V4BattleColors.Night,
        icon = { FallenIcon(AppIcon.Library, tint = V4BattleColors.Gold) },
        title = { Text("Cách chơi", Modifier.semantics { heading() }) },
        text = {
            Column(
                Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Chọn Tấn Công hoặc Đỡ Đòn theo ý định của quái, rồi trả lời câu hỏi từ vựng.")
                Text("Trả lời đúng để thi triển đòn và tích năng lượng. Đầy thanh sẽ tự tung Bão Từ.")
                Text("Chọn nâng cấp, hồi HP hoặc nhận Vé Đổi trên đường vượt 12 trận.")
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Đóng") } },
    )
}
