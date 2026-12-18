package com.fallen.debug

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.local.PreferencesFile
import com.fallen.data.remote.callable.LearningCallable
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.UUID
import org.json.JSONObject

/** Faults and deterministic AI are opt-in and restricted to this debug source set. */
internal class SampleScenarioCallable(context: Context, private val delegate: LearningCallable) : LearningCallable {
    private val prefs = PreferencesFile.get(context, "sample_scenarios")
    private val fixture by lazy { JSONObject(context.assets.open("sample-data/device.json").bufferedReader().use { it.readText() }) }
    private var failedMode: String? = null
    private val sessions = mutableMapOf<String, Map<String, Any?>>()
    private val turns = mutableMapOf<String, Int>()
    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> =
        callNullable(name, payload) ?: throw LearningException("INVALID_RESPONSE")

    override suspend fun callNullable(name: String, payload: Map<String, Any?>): Map<String, Any?>? {
        val mode = prefs.string("mode") ?: "live"
        when {
            mode == "offline" -> throw LearningException("UNAVAILABLE")
            mode == "slow" -> delay(1800)
            mode == "retry" && failedMode != mode && name in setOf("getDashboard", "getPublishedDecks", "getTopics") -> {
                failedMode = mode
                throw LearningException("UNAVAILABLE")
            }
            mode == "image-error" && name == "getImageAsset" -> throw LearningException("UNAVAILABLE")
            mode == "empty-decks" && name == "getPublishedDecks" -> return mapOf("items" to emptyList<Any>())
            mode == "empty-topics" && name == "getTopics" -> return mapOf("items" to emptyList<Any>())
            mode == "ai-limit" && name == "startChat" -> throw LearningException("AI_DAILY_LIMIT")
            mode == "ai-error" && name == "sendMessage" -> throw LearningException("AI_REPLY_UNAVAILABLE")
            mode == "conflict" && name in setOf("startStudy", "saveRating", "startGame", "saveRound", "saveProfile") -> throw LearningException("CONFLICT")
            mode == "pending" && name in setOf("startChat", "sendMessage") -> throw LearningException("COMMAND_PENDING")
        }
        if (mode == "ai-demo") {
            when (name) {
                "startChat" -> {
                    val id = "sample-local-" + UUID.randomUUID()
                    sessions[id] = payload
                    val deck = fixture.getJSONArray("decks").objects().first { it.getString("id") == payload["wordSetId"] }
                    val ids = deck.getJSONArray("wordIds")
                    return mapOf("id" to id, "version" to 1, "scenarioSnapshot" to mapOf("openingLine" to "Hello! Tell me a little about your plans today."), "referenceWordIds" to (0 until minOf(5, ids.length())).map { ids.getString(it) })
                }
                "sendMessage" -> return mapOf("turnId" to payload["turnId"], "status" to "REPLY_READY", "chatVersion" to ((payload["expectedVersion"] as Number).toInt()+1), "reply" to "That sounds interesting! What would you like to do next, and why?")
                "acknowledgeTurn" -> {
                    val id = payload["sessionId"] as String
                    val count = (turns[id] ?: 0)+1
                    turns[id] = count
                    return mapOf("turnId" to payload["turnId"], "chatVersion" to ((payload["expectedVersion"] as Number).toInt()+1), "completedTurns" to count)
                }
                "endChat" -> {
                    val id = payload["sessionId"] as String
                    val source = sessions[id].orEmpty()
                    return mapOf("sessionId" to id, "scenarioId" to source["scenarioId"], "completedTurns" to (turns[id] ?: 0), "mentionedWordIds" to emptyList<String>(), "strengths" to listOf("Bạn đã trả lời rõ ràng trong hội thoại mẫu."), "tips" to listOf("Thử thêm một câu hỏi để tiếp tục trao đổi."), "feedbackStatus" to "AVAILABLE", "endedAt" to Instant.now().toString())
                }
            }
        }
        return delegate.callNullable(name, payload)
    }

    companion object {
        val scenarios = linkedMapOf(
            "live" to "Backend thật trên emulator",
            "ai-demo" to "AI mẫu · phản hồi cố định",
            "slow" to "Mạng chậm",
            "offline" to "Backend không khả dụng",
            "retry" to "Lỗi tải lần đầu · thử lại thành công",
            "image-error" to "Ảnh tải lỗi",
            "empty-decks" to "Danh sách bộ từ trống",
            "empty-topics" to "Danh sách chủ đề trống",
            "ai-limit" to "AI hết lượt trong ngày",
            "ai-error" to "AI không có phản hồi",
            "pending" to "AI đang xử lý",
            "conflict" to "Xung đột phiên bản",
        )
    }
}
