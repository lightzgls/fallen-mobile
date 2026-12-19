package com.fallen.presentation.features.survival

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.AppIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.fallen.domain.model.SurvivalUpgrade
import com.fallen.domain.model.SurvivalDraft
import com.fallen.domain.model.SurvivalRun

private val stageBackgrounds = listOf("FOREST", "CAVE", "BEACH", "DESERT")
private val effectNumbers = Regex("""\d+(?:[.,]\d+)?%?""")

private fun SurvivalRun.completedMap(): String =
    stageBackgrounds[((wins.coerceAtLeast(1) - 1) / 3) % stageBackgrounds.size]

internal fun SurvivalRun.stageDepartureBackground(): String? =
    completedMap().takeIf { wins > 0 && it != encounter.background }

internal fun SurvivalRun.draftBackground(): String {
    return draft?.background?.takeIf { it in stageBackgrounds } ?: completedMap()
}

internal fun SurvivalRun.restBackground(): String = when (completedMap()) {
    "CAVE" -> "CAMPFIRE_CAVE"
    "BEACH" -> "CAMPFIRE_BEACH"
    else -> "CAMPFIRE"
}

@Composable
internal fun SurvivalMapBackdrop(artwork: SurvivalArt, background: String, modifier: Modifier = Modifier) {
    val image by key(background) {
        produceState<ImageBitmap?>(null, artwork) {
            value = withContext(Dispatchers.IO) { artwork.load(background.lowercase()) }
        }
    }
    Canvas(
        modifier.fillMaxSize()
            .drawWithCache {
                val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val backdrop = image
                val crop = backdrop?.let { arenaCrop(it, destination) }
                val opacity = listOf(.96f, .43f, .45f, .97f)
                val shade = Brush.verticalGradient(opacity.map { SurvivalBattleColors.Night.copy(alpha = it) })
                onDrawBehind {
                    if (backdrop != null && crop != null) {
                        drawImage(backdrop, srcOffset = crop.topLeft, srcSize = crop.size,
                            dstSize = destination, filterQuality = FilterQuality.None)
                    }
                    drawRect(shade)
                }
            },
    ) {}
}

@Composable
internal fun SurvivalDraftScreen(
    draft: SurvivalDraft,
    owned: List<SurvivalUpgrade>,
    tokens: Int,
    enabled: Boolean,
    animate: Boolean,
    choose: (String) -> Unit,
    reroll: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.chon_nang_cap),
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { heading() },
            color = SurvivalBattleColors.Light, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        )
        if (draft.options.isEmpty()) {
            Text(stringResource(R.string.chua_co_nang_cap_de_chon), color = SurvivalBattleColors.Quiet)
        } else {
            key(draft.options.map { it.id }) {
                val pager = rememberPagerState { draft.options.size }
                val scope = rememberCoroutineScope()
                val ready = enabled && !pager.isScrollInProgress
                fun move(index: Int) {
                    scope.launch { if (animate) pager.animateScrollToPage(index) else pager.scrollToPage(index) }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth().clipToBounds().testTag("survival_draft_pager"),
                    pageSpacing = 8.dp,
                    userScrollEnabled = enabled,
                    key = { draft.options[it].id },
                ) { page ->
                    val option = draft.options[page]
                    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.TopCenter) {
                        SurvivalUpgradeCard(
                            option, owned.firstOrNull { it.id == option.id },
                            enabled = ready && page == pager.settledPage,
                        ) { choose(option.id) }
                    }
                }
                if (draft.options.size > 1) {
                    Row(
                        Modifier.widthIn(max = 330.dp).fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SurvivalIconButton(
                            AppIcon.Back, "Nâng cấp trước", { move(pager.currentPage - 1) },
                            enabled = ready && pager.currentPage > 0, modifier = Modifier.testTag("survival_draft_previous"),
                        )
                        Row(
                            Modifier.semantics { stateDescription = "Nâng cấp ${pager.currentPage + 1} trên ${draft.options.size}" },
                            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(draft.options.size) { page ->
                                val active = page == pager.currentPage
                                val color = if (active) SurvivalBattleColors.Gold else SurvivalBattleColors.Frame
                                Box(Modifier.size(if (active) 9.dp else 6.dp).rotate(45f).background(color))
                            }
                        }
                        SurvivalIconButton(
                            AppIcon.Next, "Nâng cấp sau", { move(pager.currentPage + 1) },
                            enabled = ready && pager.currentPage < draft.options.lastIndex,
                            modifier = Modifier.testTag("survival_draft_next"),
                        )
                    }
                }
            }
        }
        if (tokens > 0) {
            OutlinedButton(
                reroll, Modifier.widthIn(max = 330.dp).fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp),
                enabled = enabled && draft.canReroll, shape = CutCornerShape(8.dp), border = BorderStroke(1.dp, SurvivalBattleColors.Edge),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurvivalBattleColors.Night, contentColor = SurvivalBattleColors.Light),
            ) { Text("Đổi bảng · $tokens vé") }
            if (!draft.canReroll) {
                Text(stringResource(R.string.da_xem_het_nang_cap_cung), color = SurvivalBattleColors.Quiet,
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SurvivalUpgradeCard(option: SurvivalUpgrade, owned: SurvivalUpgrade?, enabled: Boolean, choose: () -> Unit) {
    val (rarity, accent) = when (option.rarity) {
        "COMMON" -> "Thường" to Color(0xFFB5C9E8)
        "RARE" -> "Hiếm" to SurvivalBattleColors.Cyan
        "EPIC" -> "Sử thi" to SurvivalBattleColors.Gold
        else -> null to SurvivalBattleColors.Light
    }
    val level = if (option.level > 1) "Cấp ${option.level - 1} → ${option.level}" else "Cấp 1"
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("survival_upgrade_card_${option.id}")
            .survivalRewardFrame(accent).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            listOfNotNull(rarity, level).joinToString(" · "),
            Modifier.background(SurvivalBattleColors.Night, CutCornerShape(5.dp))
                .border(1.dp, accent.copy(alpha = .52f), CutCornerShape(5.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            color = accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        UpgradeEmblem(option.id, accent)
        Text(option.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center, color = SurvivalBattleColors.Light)
        option.description?.let { effect ->
            val highlighted = buildAnnotatedString {
                append(effect)
                effectNumbers.findAll(effect).forEach { number ->
                    addStyle(
                        SpanStyle(color = Color(0xFF713B26), fontWeight = FontWeight.ExtraBold),
                        number.range.first, number.range.last + 1,
                    )
                }
            }
            Text(
                highlighted,
                Modifier.fillMaxWidth().testTag("survival_upgrade_effect")
                    .background(SurvivalBattleColors.Paper, SurvivalKeyRim)
                    .padding(3.dp).border(1.dp, SurvivalBattleColors.PaperInset, SurvivalKeyFace)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                color = SurvivalBattleColors.Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            )
            owned?.description?.takeIf { it != effect }?.let { previous ->
                Text(
                    "Hiện tại · $previous", Modifier.fillMaxWidth(), color = SurvivalBattleColors.Quiet,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        for (synergy in option.synergies) {
            Text(
                "Hợp với ${synergy.title} · ${synergy.effect}", Modifier.fillMaxWidth(),
                color = SurvivalBattleColors.Quiet, style = MaterialTheme.typography.bodySmall,
            )
        }
        val colors = if (enabled) SurvivalAttackKeyColors else SurvivalDisabledKeyColors
        SurvivalPixelKey(
            Modifier.testTag("survival_upgrade_${option.id}")
                .semantics { contentDescription = "Chọn ${option.title}" },
            colors, enabled, minHeight = 48.dp, padding = PaddingValues(8.dp),
            arrangement = Arrangement.Center, onClick = choose,
        ) { Text(stringResource(R.string.chon), color = colors.ink, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun UpgradeEmblem(id: String, accent: Color) {
    val icon = when (id) {
        "C01", "R03", "R04", "E01" -> SurvivalPixelIcon.Flame
        "C03", "R06", "E05" -> SurvivalPixelIcon.Bolt
        "C04", "C07", "R05", "E04" -> SurvivalPixelIcon.Shield
        "C08", "R08" -> SurvivalPixelIcon.Heart
        "C06", "R01", "R02", "R07", "E02", "E03", "E06" -> SurvivalPixelIcon.DrainCrystal
        else -> SurvivalPixelIcon.Blades
    }
    Box(Modifier.size(width = 136.dp, height = 84.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = 3.dp.toPx()
            for (position in listOf(.12f, .20f, .80f, .88f)) {
                val center = Offset(size.width * position, size.height * if (position < .5f) .6f else .35f)
                drawRect(accent.copy(alpha = .52f), center - Offset(unit, 0f), Size(3f * unit, unit))
                drawRect(accent.copy(alpha = .52f), center - Offset(0f, unit), Size(unit, 3f * unit))
            }
        }
        val seal = CutCornerShape(23.dp)
        Box(
            Modifier.size(76.dp).background(SurvivalBattleColors.Night, seal).border(2.dp, accent, seal)
                .padding(6.dp).border(1.dp, accent.copy(alpha = .48f), CutCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
        ) { SurvivalPixelMark(icon, accent, Modifier.size(37.dp)) }
    }
}
