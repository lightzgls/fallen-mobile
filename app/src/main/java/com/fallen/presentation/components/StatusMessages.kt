package com.fallen.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.theme.DangerSurface
import com.fallen.presentation.theme.Green
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.OnDangerSurface
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SuccessSurface
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Warning
import com.fallen.presentation.theme.WarningSurface

internal enum class StatusTone { INFO, SUCCESS, WARNING, ERROR, NEUTRAL }

private data class StatusPalette(
    val container: Color,
    val content: Color,
    val border: Color,
    val defaultIcon: AppIcon,
)

@Composable
private fun statusPalette(tone: StatusTone): StatusPalette {
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        StatusTone.INFO -> StatusPalette(Tint, Primary, Primary.copy(alpha = 0.25f), AppIcon.Info)
        StatusTone.SUCCESS -> StatusPalette(SuccessSurface, Green, Green.copy(alpha = 0.30f), AppIcon.Check)
        StatusTone.WARNING -> StatusPalette(WarningSurface, Warning, Warning.copy(alpha = 0.30f), AppIcon.Warning)
        StatusTone.ERROR -> StatusPalette(DangerSurface, OnDangerSurface, Danger.copy(alpha = 0.35f), AppIcon.Warning)
        StatusTone.NEUTRAL -> StatusPalette(colors.surfaceContainer, Muted, Rule, AppIcon.Info)
    }
}

@Composable
internal fun StatusPill(
    label: String,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.INFO,
    icon: AppIcon? = null,
) {
    val palette = statusPalette(tone)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = palette.container,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                FallenIcon(icon, Modifier.size(14.dp), tint = palette.content)
            }
            Text(
                label,
                color = palette.content,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun StatusBanner(
    message: String,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.INFO,
    title: String? = null,
    icon: AppIcon? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = statusPalette(tone)
    val semanticsModifier = if (tone == StatusTone.ERROR || tone == StatusTone.WARNING) {
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    } else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(semanticsModifier),
        shape = MaterialTheme.shapes.large,
        color = palette.container,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                FallenIcon(icon ?: palette.defaultIcon, Modifier.padding(top = 2.dp).size(18.dp), tint = palette.content)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!title.isNullOrBlank()) {
                        Text(title, color = palette.content, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(message, color = palette.content, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(actionLabel, color = palette.content, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable internal fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: AppIcon? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    FallenCard(modifier, color = SurfaceLow) {
        if (icon != null) {
            Box(Modifier.size(44.dp).background(Tint, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                FallenIcon(icon, Modifier.size(22.dp), tint = Primary)
            }
        }
        Text(title, Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleLarge)
        if (subtitle != null) {
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        if (actionLabel != null && onAction != null) {
            OutlineButton(actionLabel, onClick = onAction)
        }
    }
}
@Composable internal fun CenterLoading() { Box(Modifier.lateLoading().fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Primary, modifier = Modifier.size(26.dp)) } }
@Composable internal fun ErrorText(message: String, retry: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    FallenCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.errorContainer) {
        Text(message, color = colors.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        if (retry != null) {
            TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.thu_lai), color = colors.onErrorContainer, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
