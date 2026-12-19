package com.fallen.presentation.features.survival

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalMotion
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.LocalStudyPreferences

@Composable
internal fun SurvivalIconButton(
    icon: AppIcon, label: String, click: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(13.dp)
    Surface(
        onClick = click, enabled = enabled, modifier = modifier.size(48.dp).border(1.dp, SurvivalBattleColors.Edge, shape),
        shape = shape, color = SurvivalBattleColors.Night, contentColor = SurvivalBattleColors.Light,
    ) {
        Box(contentAlignment = Alignment.Center) { FallenIcon(icon, description = label) }
    }
}

@Composable
internal fun SurvivalCommandBoard(
    bottomAligned: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme.copy(
        primary = SurvivalBattleColors.Rune,
        onPrimary = SurvivalBattleColors.Light,
        primaryContainer = SurvivalBattleColors.PaperInset,
        onPrimaryContainer = SurvivalBattleColors.Ink,
        secondaryContainer = SurvivalBattleColors.PaperInset,
        onSecondaryContainer = SurvivalBattleColors.Ink,
        surface = SurvivalBattleColors.Paper,
        onSurface = SurvivalBattleColors.Ink,
        onSurfaceVariant = SurvivalBattleColors.Rune,
        surfaceContainerLow = SurvivalBattleColors.Paper,
        surfaceContainerHigh = SurvivalBattleColors.PaperInset,
        surfaceVariant = SurvivalBattleColors.PaperInset,
        outline = SurvivalBattleColors.Frame,
        outlineVariant = SurvivalBattleColors.Edge,
    )
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalContentColor provides SurvivalBattleColors.Ink) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("survival_command_board")
                    .background(SurvivalBattleColors.Rune, CommandPanelRim)
                    .border(1.dp, SurvivalBattleColors.Light, CommandPanelRim)
                    .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 6.dp)
                    .background(Brush.verticalGradient(listOf(SurvivalBattleColors.Paper, SurvivalBattleColors.PaperInset)), SurvivalKeyRim)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, if (bottomAligned) Alignment.Bottom else Alignment.CenterVertically),
                content = content,
            )
        }
    }
}

private val CommandPanelRim = SteppedCorners(4.dp)
internal val SurvivalKeyRim: Shape = SteppedCorners(3.dp)
internal val SurvivalKeyFace: Shape = SteppedCorners(2.dp)

internal data class SurvivalKeyColors(val rim: Color, val face: Color, val highlight: Color, val ink: Color)

internal val SurvivalAttackKeyColors = SurvivalKeyColors(Color(0xFF69402F), Color(0xFFF0B767), Color(0xFFFFDC9A), Color(0xFF352116))
internal val SurvivalCorrectKeyColors = SurvivalKeyColors(Color(0xFF72532E), Color(0xFFFFE1A4), Color(0xFFFFF1C9), Color(0xFF442F19))
private val GuardKeyColors = SurvivalKeyColors(Color(0xFF253046), Color(0xFF465971), Color(0xFF8FA4B9), SurvivalBattleColors.Light)
internal val SurvivalDisabledKeyColors = SurvivalKeyColors(Color(0xFF807581), Color(0xFFD0C5C0), Color(0xFFE7DBD3), Color(0xFF514653))
internal val SurvivalAction.commandColors get() = if (this == SurvivalAction.ATTACK) SurvivalAttackKeyColors else GuardKeyColors
internal val SurvivalAction.commandIcon get() = if (this == SurvivalAction.ATTACK) SurvivalPixelIcon.Blades else SurvivalPixelIcon.Shield

@Composable
internal fun SurvivalCommandKey(
    action: SurvivalAction,
    modifier: Modifier,
    enabled: Boolean,
    prominent: Boolean,
    onClick: () -> Unit,
) {
    val colors = if (enabled) action.commandColors else SurvivalDisabledKeyColors
    val icon = action.commandIcon
    val label: @Composable () -> Unit = {
        Text(action.label, color = colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
    }
    SurvivalPixelKey(
        modifier, colors, enabled, minHeight = if (prominent) 112.dp else 56.dp,
        padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        arrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        onClick = onClick,
    ) {
        if (prominent) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SurvivalPixelMark(icon, colors.ink, Modifier.size(30.dp))
                label()
            }
        } else {
            SurvivalPixelMark(icon, colors.ink, Modifier.size(20.dp))
            label()
        }
    }
}

@Composable
internal fun SurvivalPixelKey(
    modifier: Modifier,
    colors: SurvivalKeyColors,
    enabled: Boolean,
    minHeight: Dp,
    padding: PaddingValues,
    arrangement: Arrangement.Horizontal,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val motion = LocalStudyPreferences.current.effectiveSurvivalMotion
    val travel = animateDpAsState(
        targetValue = if (pressed && motion != SurvivalMotion.REDUCED) 2.dp else 0.dp,
        animationSpec = tween(motion.duration(90f)),
        label = "command key press",
    )
    Box(
        modifier.fillMaxWidth().heightIn(min = minHeight).clip(SurvivalKeyRim).background(colors.rim)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 5.dp)
                .offset { IntOffset(0, travel.value.roundToPx()) }
                .background(if (pressed) colors.face.copy(alpha = .88f) else colors.face, SurvivalKeyFace)
                .border(if (focused) 2.dp else 1.dp, colors.highlight, SurvivalKeyFace).padding(padding),
            horizontalArrangement = arrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
