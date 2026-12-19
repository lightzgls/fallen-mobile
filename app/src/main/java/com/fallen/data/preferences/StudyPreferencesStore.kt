package com.fallen.data.preferences

import android.content.Context
import com.fallen.domain.model.Appearance
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.SurvivalMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class StudyPreferencesStore(context: Context) {
    private val prefs = PreferencesFile.get(context, FILE)
    private val current = MutableStateFlow(read())
    val state = current.asStateFlow()

    fun update(change: (StudyPreferences) -> StudyPreferences) {
        val value = change(current.value)
        prefs.edit {
            put("appearance", value.appearance.name)
            put("british_accent", value.britishAccent)
            put("auto_read", value.autoRead)
            put("haptics", value.haptics)
            put("reduce_motion", value.reduceMotion)
            put("survival_sounds", value.survivalSounds)
            put("survival_haptics", value.survivalHaptics)
            put("survival_effects", value.survivalEffects)
            put("survival_motion", value.survivalMotion.name)
            put("widget_minutes", value.widgetMinutes)
            put("reminder_minutes", value.reminderMinutes)
            put("reminder_owner", value.reminderOwner)
        }
        current.value = value
    }

    private fun read() = StudyPreferences(
        appearance = Appearance.entries.firstOrNull { it.name == prefs.string("appearance") } ?: Appearance.SYSTEM,
        britishAccent = prefs.boolean("british_accent", true),
        autoRead = prefs.boolean("auto_read", false),
        haptics = prefs.boolean("haptics", true),
        reduceMotion = prefs.boolean("reduce_motion", false),
        survivalSounds = prefs.boolean("survival_sounds", true),
        survivalHaptics = prefs.boolean("survival_haptics", true),
        survivalEffects = prefs.boolean("survival_effects", true),
        widgetMinutes = prefs.int("widget_minutes", 60),
        reminderMinutes = prefs.int("reminder_minutes", 19 * 60),
        reminderOwner = prefs.string("reminder_owner"),
        survivalMotion = SurvivalMotion.entries.firstOrNull { it.name == prefs.string("survival_motion") }
            ?: SurvivalMotion.NORMAL,
    )

    companion object {
        const val FILE = "study_preferences"
    }
}
