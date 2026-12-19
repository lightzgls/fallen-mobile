package com.fallen.domain.model

import kotlin.math.roundToInt

internal enum class Appearance(val title: String) { SYSTEM("Hệ thống"), LIGHT("Sáng"), DARK("Tối") }
internal enum class SurvivalMotion(private val durationScale: Float) {
    NORMAL(1f), REDUCED(0f);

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
    val widgetMinutes: Int = 60,
    val reminderMinutes: Int = 19 * 60,
    val reminderOwner: String? = null,
) {
    val effectiveSurvivalMotion: SurvivalMotion
        get() = if (reduceMotion) SurvivalMotion.REDUCED else SurvivalMotion.NORMAL
}
