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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.Appearance
import com.fallen.data.local.LocalStudyPreferences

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
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium),
            headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
            headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
            titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
            labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        ),
        content = content,
    )
}
