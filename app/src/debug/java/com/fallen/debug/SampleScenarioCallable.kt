package com.fallen.debug

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.preferences.PreferencesFile
import com.fallen.data.remote.callable.LearningCallable
import kotlinx.coroutines.delay

/** Simulated backend faults, opt-in and restricted to this debug source set. */
internal class SampleScenarioCallable(context: Context, private val delegate: LearningCallable) : LearningCallable {
    private val prefs = PreferencesFile.get(context, "sample_scenarios")
    private var failedMode: String? = null

    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> {
        val mode = prefs.string("mode") ?: "live"
        when {
            mode == "offline" -> throw LearningException("UNAVAILABLE")
            mode == "slow" -> delay(1800)
            mode == "retry" && failedMode != mode && name in setOf("getProfile", "getPublishedDecks") -> {
                failedMode = mode
                throw LearningException("UNAVAILABLE")
            }
            mode == "image-error" && name == "getPublicImageAsset" -> throw LearningException("UNAVAILABLE")
            mode == "empty-decks" && name == "getPublishedDecks" -> return mapOf("items" to emptyList<Any>())
            mode == "conflict" && name == "saveProfile" -> throw LearningException("CONFLICT")
        }
        return delegate.call(name, payload)
    }

    companion object {
        val scenarios = linkedMapOf(
            "live" to "Backend thật trên emulator",
            "slow" to "Mạng chậm",
            "offline" to "Backend không khả dụng",
            "retry" to "Lỗi tải lần đầu · thử lại thành công",
            "image-error" to "Ảnh tải lỗi",
            "empty-decks" to "Danh sách bộ từ trống",
            "conflict" to "Xung đột phiên bản",
        )
    }
}
