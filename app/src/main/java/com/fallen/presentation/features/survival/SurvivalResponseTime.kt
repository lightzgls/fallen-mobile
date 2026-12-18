package com.fallen.presentation.features.survival

internal class SurvivalResponseTime(private val now: () -> Long) {
    private var resumedAt: Long? = null
    private var foregroundMs = 0L

    fun resume() {
        if (resumedAt == null) resumedAt = now()
    }

    fun pause() {
        val start = resumedAt ?: return
        foregroundMs += now() - start
        resumedAt = null
    }

    fun elapsed(): Int? {
        val start = resumedAt ?: return null
        return (foregroundMs + now() - start).takeIf { it in 0L..86_400_000L }?.toInt()
    }
}
