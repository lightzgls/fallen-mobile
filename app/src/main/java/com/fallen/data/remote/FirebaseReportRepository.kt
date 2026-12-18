package com.fallen.data.remote

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Report
import com.fallen.domain.model.ReportCategory
import com.fallen.domain.model.ReportPage
import com.fallen.domain.model.ReportTarget
import com.fallen.domain.port.ReportRepository

/** Content reports through the backend callables. */
internal class FirebaseReportRepository(private val callable: LearningCallable) : ReportRepository {
    private val commands = CommandReceipts(callable)

    override suspend fun context(target: ReportTarget): String {
        val response = callable.call("getReportContext", mapOf("targetRef" to target.request))
        val snapshot = response["targetSnapshot"].asMap()
        if (snapshot.isEmpty()) throw LearningException("INVALID_RESPONSE")
        return listOfNotNull(snapshot["spelling"] as? String ?: target.title, snapshot["deckName"] as? String).joinToString(" · ")
    }

    override suspend fun submit(id: String, target: ReportTarget, category: ReportCategory, description: String): Report {
        val input = mapOf("targetRef" to target.request, "category" to category.name, "description" to description)
        val response = commands.submit("submitReport", id, input, "commandId")
        return report(response["report"].asMap())
    }

    override suspend fun history(cursor: String?): ReportPage {
        val response = callable.call("getMyReports", if (cursor == null) emptyMap() else mapOf("cursor" to cursor))
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return ReportPage(items.map { report(it.asMap()) }, response["cursor"] as? String)
    }

    override suspend fun detail(id: String): Report = report(callable.call("getMyReport", mapOf("reportId" to id)))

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
