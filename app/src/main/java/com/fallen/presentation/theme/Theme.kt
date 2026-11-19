package com.fallen.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    headlineLarge = fallenTextStyle(36, 44, FontWeight.Medium),
    headlineMedium = fallenTextStyle(28, 36, FontWeight.SemiBold),
    headlineSmall = fallenTextStyle(24, 32, FontWeight.SemiBold),
    titleLarge = fallenTextStyle(20, 28, FontWeight.SemiBold),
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
internal fun StudyTheme(content: @Composable () -> Unit) {
    val prefs by LearningGraph.get(LocalContext.current).preferences.state.collectAsStateWithLifecycle()
    val dark = when (prefs.appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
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
    MaterialTheme(
        colorScheme = if (darkTheme) darkColorScheme(
            primary = Color(0xFF9BB3FF), onPrimary = Color(0xFF142653),
            background = Color(0xFF101726), onBackground = Color(0xFFE5ECFA),
            surface = Color(0xFF192339), onSurface = Color(0xFFE5ECFA),
            surfaceVariant = Color(0xFF243353), onSurfaceVariant = Color(0xFFA7B5CE),
            outline = Color(0xFF465575), outlineVariant = Color(0xFF33415E),
        ) else lightColorScheme(
            primary = Color(0xFF345FE8), onPrimary = Color.White,
            primaryContainer = Color(0xFFE9EFFF), onPrimaryContainer = Color(0xFF2D51C7),
            background = Color(0xFFF6F8FD), onBackground = Color(0xFF21314D),
            surface = Color.White, onSurface = Color(0xFF21314D),
            surfaceVariant = Color(0xFFE9EFFF), onSurfaceVariant = Color(0xFF65738A),
            outline = Color(0xFF65738A), outlineVariant = Color(0xFFDCE3F0),
            secondary = Color(0xFF23734E), secondaryContainer = Color(0xFFE8F6ED),
        ),
        typography = FallenTypography,
        content = content,
    )
}
