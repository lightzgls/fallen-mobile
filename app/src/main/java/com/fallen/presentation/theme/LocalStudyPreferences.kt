package com.fallen.presentation.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.fallen.domain.model.StudyPreferences

/** The learner's display and study settings, provided at the root of the UI. */
internal val LocalStudyPreferences = staticCompositionLocalOf { StudyPreferences() }
