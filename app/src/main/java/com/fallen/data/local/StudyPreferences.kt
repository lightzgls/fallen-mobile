package com.fallen.data.local

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

internal enum class Appearance(val title: String) { SYSTEM("Hệ thống"), LIGHT("Sáng"), DARK("Tối") }
internal enum class SurvivalMotion(val title: String, private val durationScale: Float) {
    NORMAL("Bình thường", 1f), FAST("Nhanh", .65f), REDUCED("Giảm", 0f);

    fun duration(timelineMs: Float) = (timelineMs * durationScale).roundToInt()
}

internal data class StudyPreferences(
    val appearance: Appearance = Appearance.SYSTEM,
    val britishAccent: Boolean = true,
    val autoRead: Boolean = false,
    val haptics: Boolean = true,
    val reduceMotion: Boolean = false,
    val survivalSounds: Boolean = true,
    val survivalHaptics: Boolean = true,
    val survivalEffects: Boolean = true,
    val survivalRelaxed: Boolean = false,
    val widgetMinutes: Int = 60,
    val reminderMinutes: Int = 19 * 60,
    val reminderEnabled: Boolean = false,
    val survivalMotion: SurvivalMotion = SurvivalMotion.NORMAL,
) {
    val effectiveSurvivalMotion: SurvivalMotion
        get() = if (reduceMotion) SurvivalMotion.REDUCED else survivalMotion
}

internal val LocalStudyPreferences = staticCompositionLocalOf { StudyPreferences() }

internal class StudyPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("study_preferences", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(read())
    val state = current.asStateFlow()

    fun update(change: (StudyPreferences) -> StudyPreferences) {
        val value = change(current.value)
        prefs.edit()
            .putString("appearance", value.appearance.name)
            .putBoolean("british_accent", value.britishAccent)
            .putBoolean("auto_read", value.autoRead)
            .putBoolean("haptics", value.haptics)
            .putBoolean("reduce_motion", value.reduceMotion)
            .putBoolean("survival_sounds", value.survivalSounds)
            .putBoolean("survival_haptics", value.survivalHaptics)
            .putBoolean("survival_effects", value.survivalEffects)
            .putString("survival_motion", value.survivalMotion.name)
            .putBoolean("survival_relaxed", value.survivalRelaxed)
            .putInt("widget_minutes", value.widgetMinutes)
            .putInt("reminder_minutes", value.reminderMinutes)
            .putBoolean("reminder_enabled", value.reminderEnabled)
            .remove("reminder_owner")
            .apply()
        current.value = value
    }

    private fun read() = StudyPreferences(
        appearance = Appearance.entries.firstOrNull { it.name == prefs.getString("appearance", null) } ?: Appearance.SYSTEM,
        britishAccent = prefs.getBoolean("british_accent", true),
        autoRead = prefs.getBoolean("auto_read", false),
        haptics = prefs.getBoolean("haptics", true),
        reduceMotion = prefs.getBoolean("reduce_motion", false),
        survivalSounds = prefs.getBoolean("survival_sounds", true),
        survivalHaptics = prefs.getBoolean("survival_haptics", true),
        survivalEffects = prefs.getBoolean("survival_effects", true),
        survivalRelaxed = prefs.getBoolean("survival_relaxed", false),
        widgetMinutes = prefs.getInt("widget_minutes", 60),
        reminderMinutes = prefs.getInt("reminder_minutes", 19 * 60),
        reminderEnabled = prefs.getBoolean("reminder_enabled", prefs.contains("reminder_owner")),
        survivalMotion = SurvivalMotion.entries.firstOrNull { it.name == prefs.getString("survival_motion", null) }
            ?: SurvivalMotion.NORMAL,
    )
}
