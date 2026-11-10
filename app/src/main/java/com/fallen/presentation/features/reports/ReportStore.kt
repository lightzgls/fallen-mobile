package com.fallen.presentation.features.reports

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word

internal data class ReportTarget(val request: Map<String, Any?>, val title: String)

internal fun reportTarget(word: Word, deck: Deck?): ReportTarget? {
    if (word.id.startsWith("local:") || word.version <= 0) return null
    val request: Map<String, Any?> = if (deck == null) {
        buildMap {
            put("type", "WORD")
            put("wordId", word.id)
            put("wordVersion", word.version)
            word.releaseId?.let { put("releaseId", it) }
        }
    } else {
        mapOf("type" to "SET_WORD", "wordSetId" to deck.id, "revisionId" to deck.revisionId, "wordId" to word.id)
    }
    return ReportTarget(request, word.spelling)
}

internal enum class ReportCategory(val title: String) {
    MEANING("Nghĩa"), EXAMPLE_TRANSLATION("Ví dụ hoặc bản dịch"), IMAGE("Hình ảnh"),
    PRONUNCIATION("Phát âm"), OTHER("Khác"),
}

internal data class Report(
    val id: String,
    val category: ReportCategory?,
    val title: String,
    val description: String,
    val status: String,
    val createdAt: String,
    val publicResolution: String?,
)

internal data class ReportPage(val items: List<Report>, val cursor: String?)

internal class ReportStore(private val callable: LearningCallable) {
    private val commands = CommandReceipts(callable)

    suspend fun context(target: ReportTarget): String {
        val response = callable.call("getReportContext", mapOf("targetRef" to target.request))
        val snapshot = response["targetSnapshot"].asMap()
        if (snapshot.isEmpty()) throw LearningException("INVALID_RESPONSE")
        return listOfNotNull(snapshot["spelling"] as? String ?: target.title, snapshot["deckName"] as? String).joinToString(" · ")
    }

    suspend fun submit(id: String, target: ReportTarget, category: ReportCategory, description: String): Report {
        val input = mapOf("targetRef" to target.request, "category" to category.name, "description" to description)
        val response = commands.submit("submitReport", id, input, "commandId")
        return report(response["report"].asMap())
    }

    suspend fun history(cursor: String?): ReportPage {
        val response = callable.call("getMyReports", if (cursor == null) emptyMap() else mapOf("cursor" to cursor))
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return ReportPage(items.map { report(it.asMap()) }, response["cursor"] as? String)
    }

    suspend fun detail(id: String): Report = report(callable.call("getMyReport", mapOf("reportId" to id)))

    private fun report(data: Map<String, Any?>): Report {
        val snapshot = data["targetSnapshot"].asMap()
        val title = listOfNotNull(snapshot["spelling"] as? String, snapshot["deckName"] as? String).joinToString(" · ")
        return Report(
            id = data["reportId"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            category = ReportCategory.entries.firstOrNull { it.name == data["category"] },
            title = title.ifBlank { "Học liệu" },
            description = data["description"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            status = data["status"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            createdAt = data["createdAt"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            publicResolution = data["publicResolution"] as? String,
        )
    }
}
