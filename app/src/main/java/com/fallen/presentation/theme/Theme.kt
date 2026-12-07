package com.fallen.presentation.theme

import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.Appearance
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.R

internal val FallenFont = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
    Font(R.font.inter, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
})

internal data class FocusColors(
    val start: Color,
    val end: Color,
    val content: Color,
    val accent: Color,
)

internal data class FallenBrandColors(
    val action: Color,
    val onAction: Color,
    val success: Color,
    val successSurface: Color,
    val focus: FocusColors,
)

private val lightBrandColors = FallenBrandColors(
    action = Color(0xFF304BC4),
    onAction = Color.White,
    success = Color(0xFF246649),
    successSurface = Color(0xFFDFF2E8),
    focus = FocusColors(Color(0xFFE9EDFF), Color(0xFFDFE7FF), Color(0xFF1A2944), Color(0xFF865917)),
)
private val darkBrandColors = FallenBrandColors(
    action = Color(0xFF4967DE),
    onAction = Color(0xFFFFF9F0),
    success = Color(0xFF8DE0B4),
    successSurface = Color(0xFF183D35),
    focus = FocusColors(Color(0xFF1B2B45), Color(0xFF27385E), Color(0xFFF5F2EB), Color(0xFFFFD382)),
)
internal val LocalFallenBrandColors = staticCompositionLocalOf { lightBrandColors }

private val lightColors = lightColorScheme(
    primary = lightBrandColors.action, onPrimary = lightBrandColors.onAction,
    primaryContainer = Color(0xFFE9EDFF), onPrimaryContainer = Color(0xFF1A2944),
    background = Color(0xFFFFF9F0), onBackground = Color(0xFF1A2944),
    surface = Color(0xFFFFFDF8), onSurface = Color(0xFF1A2944),
    surfaceVariant = Color(0xFFEFF3F6), onSurfaceVariant = Color(0xFF53617A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F2EB),
    surfaceContainer = Color(0xFFF2EEE7), surfaceContainerHigh = Color(0xFFECE8E0),
    surfaceContainerHighest = Color(0xFFE7E4DD),
    outline = Color(0xFF65738A), outlineVariant = Color(0xFFE4DFD6),
    secondary = Color(0xFF53617A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4F2FF), onSecondaryContainer = Color(0xFF1A2944),
    tertiary = Color(0xFF865917), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF0D3), onTertiaryContainer = Color(0xFF865917),
    error = Color(0xFFAD3D47), onError = Color.White,
    errorContainer = Color(0xFFFFE5E0), onErrorContainer = Color(0xFF7F232E),
    inverseSurface = Color(0xFF1C2940), inverseOnSurface = Color(0xFFF5F2EB),
    inversePrimary = Color(0xFFA7B9FF), surfaceTint = lightBrandColors.action,
)

private val darkColors = darkColorScheme(
    primary = Color(0xFFA7B9FF), onPrimary = Color(0xFF10192A),
    primaryContainer = Color(0xFF27385E), onPrimaryContainer = Color(0xFFF5F2EB),
    background = Color(0xFF10192A), onBackground = Color(0xFFF5F2EB),
    surface = Color(0xFF1C2940), onSurface = Color(0xFFF5F2EB),
    surfaceVariant = Color(0xFF233247), onSurfaceVariant = Color(0xFFB5C3D8),
    surfaceContainerLowest = Color(0xFF10192A), surfaceContainerLow = Color(0xFF19253B),
    surfaceContainer = Color(0xFF233247), surfaceContainerHigh = Color(0xFF243752),
    surfaceContainerHighest = Color(0xFF344158),
    outline = Color(0xFF8190A8), outlineVariant = Color(0xFF435570),
    secondary = Color(0xFFB5C3D8), onSecondary = Color(0xFF1C2940),
    secondaryContainer = Color(0xFF243752), onSecondaryContainer = Color(0xFFF5F2EB),
    tertiary = Color(0xFFFFD382), onTertiary = Color(0xFF4D3B23),
    tertiaryContainer = Color(0xFF4D3B23), onTertiaryContainer = Color(0xFFFFD382),
    error = Color(0xFFFF9F9F), onError = Color(0xFF541E2C),
    errorContainer = Color(0xFF462C37), onErrorContainer = Color(0xFFFFE5E0),
    inverseSurface = Color(0xFFFFFDF8), inverseOnSurface = Color(0xFF1A2944),
    inversePrimary = lightBrandColors.action, surfaceTint = darkBrandColors.action,
)

private fun fallenTextStyle(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FallenFont, fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight)

private val FallenTypography = Typography(
    displayLarge = fallenTextStyle(57, 64),
    displayMedium = fallenTextStyle(45, 52),
    displaySmall = fallenTextStyle(36, 44),
    headlineLarge = fallenTextStyle(36, 44, FontWeight.SemiBold),
    headlineMedium = fallenTextStyle(30, 38, FontWeight.SemiBold),
    headlineSmall = fallenTextStyle(26, 34, FontWeight.SemiBold),
    titleLarge = fallenTextStyle(22, 30, FontWeight.SemiBold),
    titleMedium = fallenTextStyle(18, 26, FontWeight.SemiBold),
    titleSmall = fallenTextStyle(14, 20, FontWeight.SemiBold),
    bodyLarge = fallenTextStyle(16, 24),
    bodyMedium = fallenTextStyle(14, 22),
    bodySmall = fallenTextStyle(12, 18),
    labelLarge = fallenTextStyle(14, 20, FontWeight.SemiBold),
    labelMedium = fallenTextStyle(12, 18, FontWeight.Medium),
    labelSmall = fallenTextStyle(12, 18, FontWeight.Medium),
)

@Composable
internal fun StudyTheme(window: Window? = null, content: @Composable () -> Unit) {
    val prefs by LearningGraph.get(LocalContext.current).preferences.state.collectAsStateWithLifecycle()
    val dark = when (prefs.appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val view = LocalView.current
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalStudyPreferences provides prefs) {
        FallenTheme(darkTheme = dark, content = content)
    }
}

@Composable
fun FallenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) darkColors else lightColors
    val brand = if (darkTheme) darkBrandColors else lightBrandColors
    MaterialTheme(
        colorScheme = colors,
        typography = FallenTypography,
        shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onBackground,
            LocalFallenBrandColors provides brand,
            content = content,
        )
    }
}
