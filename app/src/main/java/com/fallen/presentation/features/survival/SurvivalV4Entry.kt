package com.fallen.presentation.features.survival

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.fallen.domain.model.V4Status
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4Mode

private data class EntryArt(val forest: ImageBitmap, val title: BitmapPainter, val wizard: ImageBitmap)
private val EntryPixelFont = FontFamily(Font(R.font.vt323))

private val V4Mode.title: String get() = if (this == V4Mode.ENDLESS) "Vô tận" else "Hành trình"
private val V4Mode.symbol: V4PixelIcon get() = if (this == V4Mode.ENDLESS) V4PixelIcon.Infinity else V4PixelIcon.TrailMap
private val V4Mode.accent: Color get() = if (this == V4Mode.ENDLESS) Color(0xFFBE8CFA) else Color(0xFFE3A77C)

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
    mode: V4Mode,
    endlessRecord: Int?,
    localMode: Boolean = false,
    journeyAvailable: Boolean = true,
    switchStorage: (() -> Unit)? = null,
    selectMode: (V4Mode) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf<V4Mode?>(null) }
    val savedRun = run?.takeIf { it.mode == selected && mode == selected }
    val ongoing = savedRun != null && (savedRun.status == V4Status.BATTLE || savedRun.status == V4Status.CHECKPOINT)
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
                                Image(title, SurvivalV4Title, Modifier.fillMaxSize().semantics { heading() })
                            } else {
                                Text(
                                    SurvivalV4Title, Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        for (option in if (journeyAvailable) listOf(V4Mode.ENDLESS, V4Mode.JOURNEY) else listOf(V4Mode.ENDLESS)) {
                            SurvivalV4ModeCard(option, enabled = !busy) {
                                selected = option
                                if (option != mode) selectMode(option)
                            }
                        }
                        Box(Modifier.widthIn(max = 220.dp)) {
                            EntryButton("Hướng dẫn", "v4_entry_guide", icon = AppIcon.Library) { guideOpen = true }
                        }
                    }
                }
            }
        }
        if (guideOpen) {
            SurvivalV4Guide { guideOpen = false }
        }
        if (restart && ongoing) {
            SurvivalV4RestartDialog(
                title = if (selected == V4Mode.ENDLESS) "Chơi ván Vô tận mới?" else "Bắt đầu hành trình mới?",
                enabled = enabled,
                cancel = { restart = false },
                confirm = {
                    restart = false
                    start(savedRun)
                },
            )
        } else {
            selected?.let { option ->
                SurvivalV4ModeDialog(
                    option, savedRun, ongoing, busy || option != mode, enabled && option == mode,
                    localMode = localMode,
                    switchStorage = switchStorage,
                    endlessRecord = endlessRecord,
                    failure = failure,
                    dismiss = { selected = null; restart = false },
                    resume = resume,
                    start = { if (ongoing) restart = true else start(null) },
                )
            }
        }
    }
}

@Composable
private fun SurvivalV4ModeCard(mode: V4Mode, enabled: Boolean, open: () -> Unit) {
    SurvivalV4PixelKey(
        Modifier.testTag("v4_mode_${mode.name.lowercase()}"),
        V4KeyColors(mode.accent.copy(alpha = .6f), V4BattleColors.Night, mode.accent, V4BattleColors.Light),
        enabled, 76.dp, PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), open,
    ) {
        Box(
            Modifier.size(50.dp).background(mode.accent.copy(alpha = .08f), V4KeyFace)
                .border(1.dp, mode.accent.copy(alpha = .35f), V4KeyFace),
            contentAlignment = Alignment.Center,
        ) {
            V4PixelMark(mode.symbol, mode.accent, Modifier.size(38.dp))
        }
        Text(
            mode.title, Modifier.weight(1f), color = V4BattleColors.Light,
            fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal,
            fontSize = 32.sp, lineHeight = 36.sp,
        )
        V4PixelMark(V4PixelIcon.Chevron, mode.accent, Modifier.size(14.dp))
    }
}

@Composable
private fun SurvivalV4ModeDialog(
    mode: V4Mode,
    run: V4Run?,
    ongoing: Boolean,
    loading: Boolean,
    enabled: Boolean,
    localMode: Boolean,
    switchStorage: (() -> Unit)?,
    endlessRecord: Int?,
    failure: @Composable () -> Unit,
    dismiss: () -> Unit,
    resume: () -> Unit,
    start: () -> Unit,
) {
    Dialog(onDismissRequest = dismiss) {
        Column(
            Modifier.widthIn(max = 380.dp).fillMaxWidth().testTag("v4_mode_dialog")
                .survivalV4RewardFrame(mode.accent)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                V4PixelMark(mode.symbol, mode.accent, Modifier.size(36.dp))
                Text(
                    mode.title, Modifier.weight(1f).semantics { heading() },
                    color = V4BattleColors.Light, fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal,
                    fontSize = 32.sp, lineHeight = 36.sp,
                )
            }
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                if (localMode || (mode == V4Mode.ENDLESS && switchStorage != null)) {
                    Text(if (localMode) "Ván trên máy" else "Ván trực tuyến", color = V4BattleColors.Light)
                    if (switchStorage != null) TextButton(onClick = switchStorage) {
                        Text(if (localMode) "Chuyển sang trực tuyến" else "Chơi ngoại tuyến", color = mode.accent)
                    }
                }
                failure()
                if (mode == V4Mode.ENDLESS && endlessRecord != null) {
                    SurvivalV4RecordCard(endlessRecord)
                }
                if (ongoing) {
                    EntryButton("Tiếp tục", "v4_entry_resume", primary = true, enabled = enabled, onClick = resume)
                }
                EntryButton("Chơi mới", "v4_start", primary = !ongoing, enabled = enabled, onClick = start)
                if (run != null && !ongoing) {
                    EntryButton("Xem kết quả", "v4_entry_resume", enabled = enabled, onClick = resume)
                }
            }
            TextButton(onClick = dismiss, modifier = Modifier.testTag("v4_close_mode")) {
                Text("Đóng", fontFamily = EntryPixelFont, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun SurvivalV4RecordCard(wins: Int) {
    Row(
        Modifier.fillMaxWidth().testTag("v4_endless_record")
            .background(V4BattleColors.Night.copy(alpha = .62f), V4KeyRim)
            .border(1.dp, V4BattleColors.Gold.copy(alpha = .5f), V4KeyRim).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        V4PixelMark(V4PixelIcon.Laurel, V4BattleColors.Gold, Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text("Kỷ lục cao nhất", color = V4BattleColors.Quiet, fontFamily = EntryPixelFont, fontSize = 24.sp, lineHeight = 28.sp)
            Text(
                if (wins > 0) "$wins trận đã vượt" else "Chưa có kỷ lục",
                color = V4BattleColors.Gold, fontFamily = EntryPixelFont, fontSize = 28.sp, lineHeight = 32.sp,
            )
        }
    }
}

@Composable
private fun SurvivalV4RestartDialog(title: String, enabled: Boolean, cancel: () -> Unit, confirm: () -> Unit) {
    val holdColors = V4KeyColors(V4BattleColors.Night, V4BattleColors.Sky, V4BattleColors.Edge, V4BattleColors.Light)
    val newColors = if (enabled) V4AttackKeyColors else V4DisabledKeyColors
    Dialog(onDismissRequest = cancel) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("v4_restart_dialog")
                .survivalV4RewardFrame(V4BattleColors.Gold)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).background(V4BattleColors.Night, V4KeyRim)
                        .border(1.dp, V4BattleColors.Gold, V4KeyRim),
                    contentAlignment = Alignment.Center,
                ) {
                    V4PixelMark(V4PixelIcon.Restart, V4BattleColors.Gold, Modifier.size(22.dp))
                }
                Text(
                    title, Modifier.weight(1f).semantics { heading() },
                    color = V4BattleColors.Light, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text(
                "Ván mới sẽ thay thế tiến độ của ván đang chơi.", color = V4BattleColors.Quiet,
                style = MaterialTheme.typography.bodyMedium,
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val buttons: @Composable (Modifier) -> Unit = { modifier ->
                    SurvivalV4PixelKey(
                        modifier.testTag("v4_cancel_restart"), holdColors, true,
                        48.dp, PaddingValues(8.dp), Arrangement.Center, cancel,
                    ) {
                        Text("Hủy", color = holdColors.ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    SurvivalV4PixelKey(
                        modifier.testTag("v4_confirm_restart"), newColors, enabled,
                        48.dp, PaddingValues(8.dp), Arrangement.Center, confirm,
                    ) {
                        Text("Chơi mới", color = newColors.ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
                if (maxWidth < 240.dp || LocalDensity.current.fontScale >= 1.45f) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons(Modifier) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons(Modifier.weight(1f)) }
                }
            }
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
    val colors = when {
        !enabled -> V4DisabledKeyColors
        primary -> V4AttackKeyColors
        else -> V4KeyColors(Color(0xFF42354B), V4BattleColors.Night, V4BattleColors.Edge, V4BattleColors.Light)
    }
    SurvivalV4PixelKey(
        Modifier.testTag(tag), colors, enabled, 54.dp,
        PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), onClick,
    ) {
        if (icon != null) {
            V4PixelMark(V4PixelIcon.Book, colors.ink, Modifier.size(22.dp))
        }
        Text(label, color = colors.ink, fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 36.sp)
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                GuideSection("Hai chế độ") {
                    Text("Hành trình · Vượt qua 12 trận và hạ Fire Worm.")
                    Text("Vô tận · Hạ Fire Worm rồi đi tiếp. Kỷ lục được ghi khi hết HP.")
                }
                GuideSection("Chọn đòn cho mỗi lượt") {
                    Text("Chọn Tấn Công để gây sát thương hoặc Đỡ Đòn để giảm sát thương từ đòn đánh của quái.")
                    Text("Trả lời đúng để thi triển đòn đã chọn. Nếu trả lời sai, đòn của bạn thất bại và quái vẫn thực hiện ý định của nó.")
                }
                GuideSection("Nhìn biểu tượng trên đầu quái") {
                    GuideIntent(V4EnemyIntent.ATTACK, "Quái sẽ đánh trong lượt này. Chọn Đỡ Đòn và trả lời đúng để giảm sát thương.")
                    GuideIntent(V4EnemyIntent.CHARGE, "Quái chuẩn bị đòn mạnh cho lượt sau. Bạn có thể tranh thủ tấn công trong lượt này.")
                    GuideIntent(V4EnemyIntent.SHIELD, "Quái dựng khiên. Sát thương đánh vào khiên trước khi trừ HP.")
                    GuideIntent(V4EnemyIntent.DRAIN, "Quái lấy bớt năng lượng đang tích trên thanh của bạn.")
                    GuideIntent(V4EnemyIntent.REST, "Quái nghỉ một lượt để hồi một phần HP.")
                }
                GuideSection("Trả lời câu hỏi từ vựng") {
                    Text("Có câu chọn nghĩa, chọn từ tiếng Anh, điền vào câu, nghe và chọn từ, xếp chữ hoặc chọn từ đồng nghĩa.")
                    Text("Ở câu nghe, bấm loa để phát từ. Nếu máy chưa có giọng đọc tiếng Anh, chọn Đổi sang chọn từ.")
                }
                GuideSection("Năng lượng và Bão Từ") {
                    Text("Mỗi lần Tấn Công hoặc Đỡ Đòn thành công cộng 1 năng lượng. Theo dõi thanh có hình tia sét bên dưới HP của pháp sư.")
                    Text("Đầy 5 năng lượng, pháp sư tự tung Bão Từ và dùng hết thanh. Nếu quái đã bị hạ, năng lượng đầy được giữ để tung Bão Từ khi mở trận kế tiếp.")
                }
                GuideSection("Nâng cấp và điểm nghỉ") {
                    Text("Vuốt ngang để xem các thẻ rồi chọn một nâng cấp. Nếu có Vé Đổi, bạn có thể dùng vé để đổi bảng nâng cấp.")
                    Text("Ở điểm nghỉ, chọn hồi HP hoặc nhận Vé Đổi. Sau khi chọn, nhân vật sẽ tiếp tục hành trình.")
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Đóng") } },
    )
}

@Composable
private fun GuideSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
            color = V4BattleColors.Gold, fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun GuideIntent(intent: V4EnemyIntent, explanation: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SurvivalV4IntentMarker(intent)
        Column(Modifier.weight(1f)) {
            Text(intent.label, fontWeight = FontWeight.Bold)
            Text(explanation)
        }
    }
}
