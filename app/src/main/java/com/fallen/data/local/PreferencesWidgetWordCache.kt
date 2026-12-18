package com.fallen.data.local

import android.content.Context
import com.fallen.domain.port.WidgetWordCache

internal class PreferencesWidgetWordCache(context: Context) : WidgetWordCache {
    private val file = PreferencesFile.get(context, "study_widget")

    override fun read(): String? = file.string("word")
    override fun write(json: String) = file.edit { put("word", json) }
    override fun clear() = file.edit { clear() }
}
