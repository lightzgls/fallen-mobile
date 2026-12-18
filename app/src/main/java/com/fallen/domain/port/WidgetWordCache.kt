package com.fallen.domain.port

/** The word the home-screen widget showed last, as JSON, so it can redraw before the next word loads. */
internal interface WidgetWordCache {
    fun read(): String?
    fun write(json: String)
    fun clear()
}
