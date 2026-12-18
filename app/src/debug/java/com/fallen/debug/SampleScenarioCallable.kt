package com.fallen.debug

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.local.PreferencesFile
import com.fallen.data.remote.callable.LearningCallable
import kotlinx.coroutines.delay

/** Simulated backend faults, opt-in and restricted to this debug source set. */
internal class SampleScenarioCallable(context: Context, private val delegate: LearningCallable) : LearningCallable {
    private val prefs = PreferencesFile.get(context, "sample_scenarios")
    private var failedMode: String? = null
    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> =
        callNullable(name, payload) ?: throw LearningException("INVALID_RESPONSE")

    override suspend fun callNullable(name: String, payload: Map<String, Any?>): Map<String, Any?>? {
        val mode = prefs.string("mode") ?: "live"
        when {
            mode == "offline" -> throw LearningException("UNAVAILABLE")
            mode == "slow" -> delay(1800)
            mode == "retry" && failedMode != mode && name in setOf("getDashboard", "getPublishedDecks", "getLearningTopics") -> {
                failedMode = mode
                throw LearningException("UNAVAILABLE")
            }
            mode == "image-error" && name == "getImageAsset" -> throw LearningException("UNAVAILABLE")
            mode == "empty-decks" && name == "getPublishedDecks" -> return mapOf("items" to emptyList<Any>())
            mode == "empty-topics" && name == "getLearningTopics" -> return mapOf("items" to emptyList<Any>())
            mode == "conflict" && name in setOf("startStudy", "saveRating", "startGame", "saveRound", "saveProfile") -> throw LearningException("CONFLICT")
        }
        return delegate.callNullable(name, payload)
    }

    companion object {
        val scenarios = linkedMapOf(
            "live" to "Backend thật trên emulator",
            "slow" to "Mạng chậm",
            "offline" to "Backend không khả dụng",
            "retry" to "Lỗi tải lần đầu · thử lại thành công",
            "image-error" to "Ảnh tải lỗi",
            "empty-decks" to "Danh sách bộ từ trống",
            "empty-topics" to "Danh sách chủ đề trống",
            "conflict" to "Xung đột phiên bản",
        )
    }
}
