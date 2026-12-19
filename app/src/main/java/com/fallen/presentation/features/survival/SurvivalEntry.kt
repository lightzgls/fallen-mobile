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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.fallen.R
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class EntryArt(val forest: ImageBitmap, val title: BitmapPainter, val wizard: ImageBitmap)
private val EntryPixelFont = FontFamily(Font(R.font.vt323))

private val SurvivalMode.title: String get() = if (this == SurvivalMode.ENDLESS) "Vô tận" else "Hành trình"
private val SurvivalMode.symbol: SurvivalPixelIcon get() = if (this == SurvivalMode.ENDLESS) SurvivalPixelIcon.Infinity else SurvivalPixelIcon.TrailMap
private val SurvivalMode.accent: Color get() = if (this == SurvivalMode.ENDLESS) Color(0xFFBE8CFA) else Color(0xFFE3A77C)

@Composable
internal fun SurvivalEntry(
    artwork: SurvivalArt,
    run: SurvivalRun?,
    busy: Boolean,
    enabled: Boolean,
    back: () -> Unit,
    failure: @Composable () -> Unit,
    resume: () -> Unit,
    start: () -> Unit,
    mode: SurvivalMode,
    endlessRecord: Int?,
    selectMode: (SurvivalMode) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf<SurvivalMode?>(null) }
    val savedRun = run?.takeIf { it.mode == selected && mode == selected }
    val ongoing = savedRun != null && (savedRun.status == SurvivalStatus.BATTLE || savedRun.status == SurvivalStatus.CHECKPOINT)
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
    SurvivalTheme {
        Box(Modifier.fillMaxSize().background(SurvivalBattleColors.Night).testTag("survival_entry")) {
            art?.let { SurvivalEntryScene(it) }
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
                        SurvivalIconButton(AppIcon.Back, "Quay lại", back, modifier = Modifier.align(Alignment.Start))
                        Box(
                            Modifier.padding(top = 18.dp, bottom = 24.dp)
                                .width(titleWidth).height(titleWidth * .56f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val title = art?.title
                            if (title != null) {
                                Image(title, SurvivalTitle, Modifier.fillMaxSize().semantics { heading() })
                            } else {
                                Text(
                                    SurvivalTitle, Modifier.semantics { heading() },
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
                        for (option in listOf(SurvivalMode.ENDLESS, SurvivalMode.JOURNEY)) {
                            SurvivalModeCard(option, enabled = !busy) {
                                selected = option
                                if (option != mode) selectMode(option)
                            }
                        }
                        Box(Modifier.widthIn(max = 220.dp)) {
                            EntryButton("Hướng dẫn", "survival_entry_guide", icon = AppIcon.Library) { guideOpen = true }
                        }
                    }
                }
            }
        }
        if (guideOpen) {
            SurvivalGuide { guideOpen = false }
        }
        if (restart && ongoing) {
            SurvivalRestartDialog(
                title = if (selected == SurvivalMode.ENDLESS) "Chơi ván Vô tận mới?" else "Bắt đầu hành trình mới?",
                enabled = enabled,
                cancel = { restart = false },
                confirm = {
                    restart = false
                    start()
                },
            )
        } else {
            selected?.let { option ->
                SurvivalModeDialog(
                    option, savedRun, ongoing, busy || option != mode, enabled && option == mode,
                    endlessRecord = endlessRecord,
                    failure = failure,
                    dismiss = { selected = null; restart = false },
                    resume = resume,
                    start = { if (ongoing) restart = true else start() },
                )
            }
        }
    }
}

@Composable
private fun SurvivalModeCard(mode: SurvivalMode, enabled: Boolean, open: () -> Unit) {
    SurvivalPixelKey(
        Modifier.testTag("survival_mode_${mode.name.lowercase()}"),
        SurvivalKeyColors(mode.accent.copy(alpha = .6f), SurvivalBattleColors.Night, mode.accent, SurvivalBattleColors.Light),
        enabled, 76.dp, PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), open,
    ) {
        Box(
            Modifier.size(50.dp).background(mode.accent.copy(alpha = .08f), SurvivalKeyFace)
                .border(1.dp, mode.accent.copy(alpha = .35f), SurvivalKeyFace),
            contentAlignment = Alignment.Center,
        ) {
            SurvivalPixelMark(mode.symbol, mode.accent, Modifier.size(38.dp))
        }
        Text(
            mode.title, Modifier.weight(1f), color = SurvivalBattleColors.Light,
            fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal,
            fontSize = 32.sp, lineHeight = 36.sp,
        )
        SurvivalPixelMark(SurvivalPixelIcon.Chevron, mode.accent, Modifier.size(14.dp))
    }
}

@Composable
private fun SurvivalModeDialog(
    mode: SurvivalMode,
    run: SurvivalRun?,
    ongoing: Boolean,
    loading: Boolean,
    enabled: Boolean,
    endlessRecord: Int?,
    failure: @Composable () -> Unit,
    dismiss: () -> Unit,
    resume: () -> Unit,
    start: () -> Unit,
) {
    Dialog(onDismissRequest = dismiss) {
        Column(
            Modifier.widthIn(max = 380.dp).fillMaxWidth().testTag("survival_mode_dialog")
                .survivalRewardFrame(mode.accent)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SurvivalPixelMark(mode.symbol, mode.accent, Modifier.size(36.dp))
                Text(
                    mode.title, Modifier.weight(1f).semantics { heading() },
                    color = SurvivalBattleColors.Light, fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal,
                    fontSize = 32.sp, lineHeight = 36.sp,
                )
            }
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                failure()
                if (mode == SurvivalMode.ENDLESS && endlessRecord != null) {
                    SurvivalRecordCard(endlessRecord)
                }
                if (ongoing) {
                    EntryButton("Tiếp tục", "survival_entry_resume", primary = true, enabled = enabled, onClick = resume)
                }
                EntryButton("Chơi mới", "survival_start", primary = !ongoing, enabled = enabled, onClick = start)
                if (run != null && !ongoing) {
                    EntryButton("Xem kết quả", "survival_entry_resume", enabled = enabled, onClick = resume)
                }
            }
            TextButton(onClick = dismiss, modifier = Modifier.testTag("survival_close_mode")) {
                Text(stringResource(R.string.dong), fontFamily = EntryPixelFont, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun SurvivalRecordCard(wins: Int) {
    Row(
        Modifier.fillMaxWidth().testTag("survival_endless_record")
            .background(SurvivalBattleColors.Night.copy(alpha = .62f), SurvivalKeyRim)
            .border(1.dp, SurvivalBattleColors.Gold.copy(alpha = .5f), SurvivalKeyRim).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SurvivalPixelMark(SurvivalPixelIcon.Laurel, SurvivalBattleColors.Gold, Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ky_luc_cao_nhat), color = SurvivalBattleColors.Quiet, fontFamily = EntryPixelFont, fontSize = 24.sp, lineHeight = 28.sp)
            Text(
                if (wins > 0) "$wins trận đã vượt" else "Chưa có kỷ lục",
                color = SurvivalBattleColors.Gold, fontFamily = EntryPixelFont, fontSize = 28.sp, lineHeight = 32.sp,
            )
        }
    }
}

@Composable
private fun SurvivalRestartDialog(title: String, enabled: Boolean, cancel: () -> Unit, confirm: () -> Unit) {
    val holdColors = SurvivalKeyColors(SurvivalBattleColors.Night, SurvivalBattleColors.Sky, SurvivalBattleColors.Edge, SurvivalBattleColors.Light)
    val newColors = if (enabled) SurvivalAttackKeyColors else SurvivalDisabledKeyColors
    Dialog(onDismissRequest = cancel) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("survival_restart_dialog")
                .survivalRewardFrame(SurvivalBattleColors.Gold)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).background(SurvivalBattleColors.Night, SurvivalKeyRim)
                        .border(1.dp, SurvivalBattleColors.Gold, SurvivalKeyRim),
                    contentAlignment = Alignment.Center,
                ) {
                    SurvivalPixelMark(SurvivalPixelIcon.Restart, SurvivalBattleColors.Gold, Modifier.size(22.dp))
                }
                Text(
                    title, Modifier.weight(1f).semantics { heading() },
                    color = SurvivalBattleColors.Light, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text(
                stringResource(R.string.van_moi_se_thay_the_tien), color = SurvivalBattleColors.Quiet,
                style = MaterialTheme.typography.bodyMedium,
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val buttons: @Composable (Modifier) -> Unit = { modifier ->
                    SurvivalPixelKey(
                        modifier.testTag("survival_cancel_restart"), holdColors, true,
                        48.dp, PaddingValues(8.dp), Arrangement.Center, cancel,
                    ) {
                        Text(stringResource(R.string.huy), color = holdColors.ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    SurvivalPixelKey(
                        modifier.testTag("survival_confirm_restart"), newColors, enabled,
                        48.dp, PaddingValues(8.dp), Arrangement.Center, confirm,
                    ) {
                        Text(stringResource(R.string.choi_moi), color = newColors.ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
private fun SurvivalEntryScene(art: EntryArt) {
    val shade = Brush.verticalGradient(
        0f to SurvivalBattleColors.Night.copy(alpha = .08f),
        .66f to SurvivalBattleColors.Night.copy(alpha = 0f),
        1f to SurvivalBattleColors.Night.copy(alpha = .70f),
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
        !enabled -> SurvivalDisabledKeyColors
        primary -> SurvivalAttackKeyColors
        else -> SurvivalKeyColors(Color(0xFF42354B), SurvivalBattleColors.Night, SurvivalBattleColors.Edge, SurvivalBattleColors.Light)
    }
    SurvivalPixelKey(
        Modifier.testTag(tag), colors, enabled, 54.dp,
        PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), onClick,
    ) {
        if (icon != null) {
            SurvivalPixelMark(SurvivalPixelIcon.Book, colors.ink, Modifier.size(22.dp))
        }
        Text(label, color = colors.ink, fontFamily = EntryPixelFont, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 36.sp)
    }
}

@Composable
private fun SurvivalGuide(close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        shape = CutCornerShape(14.dp),
        containerColor = SurvivalBattleColors.Night,
        icon = { FallenIcon(AppIcon.Library, tint = SurvivalBattleColors.Gold) },
        title = { Text(stringResource(R.string.cach_choi), Modifier.semantics { heading() }) },
        text = {
            Column(
                Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                GuideSection("Hai chế độ") {
                    Text(stringResource(R.string.hanh_trinh_vuot_qua_12_tran))
                    Text(stringResource(R.string.vo_tan_ha_fire_worm_roi))
                }
                GuideSection("Chọn đòn cho mỗi lượt") {
                    Text(stringResource(R.string.chon_tan_cong_de_gay_sat))
                    Text(stringResource(R.string.tra_loi_dung_de_thi_trien))
                }
                GuideSection("Nhìn biểu tượng trên đầu quái") {
                    GuideIntent(SurvivalEnemyIntent.ATTACK, "Quái sẽ đánh trong lượt này. Chọn Đỡ Đòn và trả lời đúng để giảm sát thương.")
                    GuideIntent(SurvivalEnemyIntent.CHARGE, "Quái chuẩn bị đòn mạnh cho lượt sau. Bạn có thể tranh thủ tấn công trong lượt này.")
                    GuideIntent(SurvivalEnemyIntent.SHIELD, "Quái dựng khiên. Sát thương đánh vào khiên trước khi trừ HP.")
                    GuideIntent(SurvivalEnemyIntent.DRAIN, "Quái lấy bớt năng lượng đang tích trên thanh của bạn.")
                    GuideIntent(SurvivalEnemyIntent.REST, "Quái nghỉ một lượt để hồi một phần HP.")
                }
                GuideSection("Trả lời câu hỏi từ vựng") {
                    Text(stringResource(R.string.co_cau_chon_nghia_chon_tu))
                    Text(stringResource(R.string.o_cau_nghe_bam_loa_de))
                }
                GuideSection("Năng lượng và Bão Từ") {
                    Text(stringResource(R.string.moi_lan_tan_cong_hoac_do))
                    Text(stringResource(R.string.day_5_nang_luong_phap_su))
                }
                GuideSection("Nâng cấp và điểm nghỉ") {
                    Text(stringResource(R.string.vuot_ngang_de_xem_cac_the))
                    Text(stringResource(R.string.o_diem_nghi_chon_hoi_hp))
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.dong)) } },
    )
}

@Composable
private fun GuideSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
            color = SurvivalBattleColors.Gold, fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun GuideIntent(intent: SurvivalEnemyIntent, explanation: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SurvivalIntentMarker(intent)
        Column(Modifier.weight(1f)) {
            Text(intent.label, fontWeight = FontWeight.Bold)
            Text(explanation)
        }
    }
}
