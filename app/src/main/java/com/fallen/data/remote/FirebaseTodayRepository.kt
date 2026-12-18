package com.fallen.data.remote

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.Dashboard
import com.fallen.domain.port.StatsRepository
import com.fallen.domain.port.TodayRepository
import java.time.LocalDate

/** The Today dashboard counts from the backend callables. */
internal class FirebaseTodayRepository(private val callable: LearningCallable) : TodayRepository {
    override val stats: StatsRepository = FirebaseStatsRepository(callable)

    override suspend fun load(): Dashboard {
        val response = callable.call("getDashboard", emptyMap())
        return Dashboard(
            date = LocalDate.parse(response["asOfDay"] as? String ?: throw LearningException("INVALID_RESPONSE")),
            due = response.number("dueCount"),
            remembered = response.number("learnedCount"),
        )
    }

    override suspend fun growth(date: LocalDate): List<ChartDay> =
        stats.chart(date, minOf(date.withDayOfMonth(1), date.minusDays(7)))

    private fun Map<String, Any?>.number(field: String) =
        (get(field) as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
}
