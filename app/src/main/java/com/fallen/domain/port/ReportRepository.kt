package com.fallen.domain.port

import com.fallen.domain.model.Report
import com.fallen.domain.model.ReportCategory
import com.fallen.domain.model.ReportPage
import com.fallen.domain.model.ReportTarget

/** Reports a learner files about dictionary or deck content. */
internal interface ReportRepository {
    suspend fun context(target: ReportTarget): String
    suspend fun submit(id: String, target: ReportTarget, category: ReportCategory, description: String): Report
    suspend fun history(cursor: String?): ReportPage
    suspend fun detail(id: String): Report
}
