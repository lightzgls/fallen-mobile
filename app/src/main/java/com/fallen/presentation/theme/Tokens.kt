package com.fallen.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/* Short names for the theme colours the screens use; they follow light and dark mode. */
internal val Paper: Color @Composable get() = MaterialTheme.colorScheme.background
internal val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
internal val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val Primary: Color @Composable get() = MaterialTheme.colorScheme.primary
internal val OnPrimary: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
internal val Tint: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
internal val Rule: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
internal val Green: Color @Composable get() = LocalFallenBrandColors.current.success
internal val SuccessSurface: Color @Composable get() = LocalFallenBrandColors.current.successSurface
internal val White: Color @Composable get() = MaterialTheme.colorScheme.surface
internal val SurfaceLow: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
internal val Warning: Color @Composable get() = MaterialTheme.colorScheme.tertiary
internal val WarningSurface: Color @Composable get() = MaterialTheme.colorScheme.tertiaryContainer
internal val Danger: Color @Composable get() = MaterialTheme.colorScheme.error
internal val OnDanger: Color @Composable get() = MaterialTheme.colorScheme.onError
internal val DangerSurface: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
internal val OnDangerSurface: Color @Composable get() = MaterialTheme.colorScheme.onErrorContainer
internal val Radius = RoundedCornerShape(24.dp)
