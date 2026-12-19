package com.fallen.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.fallen.presentation.theme.LocalStudyPreferences
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.LocalFallenBrandColors
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.theme.OnDanger
import com.fallen.presentation.theme.DangerSurface
import com.fallen.presentation.theme.OnDangerSurface
import com.fallen.presentation.theme.Radius

@Composable
internal fun PronounceButton(
    label: String,
    tag: String,
    icon: AppIcon? = null,
    containerColor: Color = White,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag),
        shape = Radius, color = containerColor, contentColor = Primary) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (icon != null) FallenIcon(icon, Modifier.size(18.dp), tint = Primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RowScope.ButtonLabelContent(
    label: String,
    style: androidx.compose.ui.text.TextStyle,
    loading: Boolean,
    leadingIcon: String? = null,
    trailingIcon: AppIcon? = null,
) {
    if (loading) {
        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
    } else if (leadingIcon != null) {
        Asset(leadingIcon, Modifier.size(20.dp), tint = LocalContentColor.current)
        Spacer(Modifier.width(8.dp))
    }
    if (trailingIcon == null || loading) {
        Text(
            label,
            if (leadingIcon == null && !loading) Modifier.fillMaxWidth() else Modifier,
            style = style,
            textAlign = TextAlign.Center,
        )
    } else {
        Text(label, Modifier.weight(1f), style = style)
        Spacer(Modifier.width(8.dp))
        FallenIcon(trailingIcon, Modifier.size(20.dp))
    }
}

@Composable
internal fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: String? = null,
    enabled: Boolean = true,
    trailingIcon: AppIcon? = null,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed && !LocalStudyPreferences.current.reduceMotion) 0.982f else 1f,
        animationSpec = if (LocalStudyPreferences.current.reduceMotion) snap() else tween(if (pressed) 80 else 140),
        label = "action_press",
    )
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        interactionSource = interactions,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        colors = primaryActionColors(),
    ) {
        ButtonLabelContent(
            label = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            loading = loading,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
internal fun DestructiveButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    val active = enabled && !loading
    val labelStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = active,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (active) Danger else Rule),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = DangerSurface,
                contentColor = OnDangerSurface,
                disabledContainerColor = Rule,
                disabledContentColor = Muted,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) { ButtonLabelContent(label, labelStyle, loading) }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = active,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = Danger,
                contentColor = OnDanger,
                disabledContainerColor = Rule,
                disabledContentColor = Muted,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) { ButtonLabelContent(label, labelStyle, loading) }
    }
}

@Composable
internal fun primaryActionColors(): ButtonColors {
    val brand = LocalFallenBrandColors.current
    return ButtonDefaults.buttonColors(
        containerColor = brand.action,
        contentColor = brand.onAction,
        disabledContainerColor = Rule,
        disabledContentColor = Muted,
    )
}

@Composable internal fun OutlineButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, Rule),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = White, contentColor = Primary, disabledContentColor = Muted),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        ButtonLabelContent(label, MaterialTheme.typography.labelLarge, loading)
    }
}
internal data class RatingColors(val container: Color, val content: Color)

@Composable
internal fun ratingColors(remembered: Boolean): RatingColors {
    val colors = MaterialTheme.colorScheme
    return if (remembered) RatingColors(colors.primary, colors.onPrimary)
    else RatingColors(colors.surface, colors.primary)
}

@Composable internal fun RatingButton(
    label: String,
    enabled: Boolean,
    remembered: Boolean,
    modifier: Modifier = Modifier,
    preserveActiveColors: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = ratingColors(remembered)
    val showActiveColors = enabled || preserveActiveColors
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (showActiveColors) colors.content.copy(alpha = 0.65f) else Rule),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.container,
            contentColor = colors.content,
            disabledContainerColor = if (preserveActiveColors) colors.container else Rule,
            disabledContentColor = if (preserveActiveColors) colors.content else Muted,
        ),
        contentPadding = PaddingValues(10.dp),
    ) {
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f) {
            FallenIcon(if (remembered) AppIcon.Check else AppIcon.History, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
