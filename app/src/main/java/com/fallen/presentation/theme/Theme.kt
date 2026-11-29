package com.fallen.presentation.theme

import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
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

internal val FallenFont = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
    Font(R.font.inter, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
})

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
    val colors = if (darkTheme) darkColorScheme(
            primary = Color(0xFFA4D5BE), onPrimary = Color(0xFF103C2C),
            primaryContainer = Color(0xFF244D3D), onPrimaryContainer = Color(0xFFD8F1E3),
            background = Color(0xFF111B17), onBackground = Color(0xFFE5ECE6),
            surface = Color(0xFF1B2821), onSurface = Color(0xFFE5ECE6),
            surfaceVariant = Color(0xFF2A3B31), onSurfaceVariant = Color(0xFFA9B9AE),
            surfaceContainer = Color(0xFF223128), surfaceContainerLow = Color(0xFF18241E),
            surfaceContainerLowest = Color(0xFF0C1510), surfaceContainerHigh = Color(0xFF2A3B31), surfaceContainerHighest = Color(0xFF34463A),
            outline = Color(0xFF88998E), outlineVariant = Color(0xFF34463A),
            secondary = Color(0xFFB9CBBF), onSecondary = Color(0xFF243A2C),
            secondaryContainer = Color(0xFF304538), onSecondaryContainer = Color(0xFFDDEBDF),
            tertiary = Color(0xFFE9BC8E), onTertiary = Color(0xFF492A10),
            tertiaryContainer = Color(0xFF503821), onTertiaryContainer = Color(0xFFFFDCB9),
            error = Color(0xFFFFB4AB), errorContainer = Color(0xFF542D29),
        ) else lightColorScheme(
            primary = Color(0xFF205B45), onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE3EFE5), onPrimaryContainer = Color(0xFF173E2D),
            background = Color(0xFFF5F6F0), onBackground = Color(0xFF1F3027),
            surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1F3027),
            surfaceVariant = Color(0xFFEDF0E8), onSurfaceVariant = Color(0xFF67766B),
            surfaceContainer = Color(0xFFEBEEE5), surfaceContainerLow = Color(0xFFF0F3EB),
            surfaceContainerLowest = Color.White, surfaceContainerHigh = Color(0xFFE6EBE1), surfaceContainerHighest = Color(0xFFDFE5DA),
            outline = Color(0xFF7B8B7E), outlineVariant = Color(0xFFDDE5D9),
            secondary = Color(0xFF536B5B), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE5EBDD), onSecondaryContainer = Color(0xFF354A3B),
            tertiary = Color(0xFF925B28), onTertiary = Color.White,
            tertiaryContainer = Color(0xFFF5E8D5), onTertiaryContainer = Color(0xFF68421D),
            error = Color(0xFFAE3E35), errorContainer = Color(0xFFFBE9E3),
        )
    MaterialTheme(
        colorScheme = colors,
        typography = FallenTypography,
        shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
