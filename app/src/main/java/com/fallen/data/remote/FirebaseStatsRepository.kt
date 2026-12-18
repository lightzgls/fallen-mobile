package com.fallen.data.remote

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.asMap
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import com.fallen.domain.port.StatsRepository
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Learning statistics from the backend callables. */
internal class FirebaseStatsRepository(private val callable: LearningCallable) : StatsRepository {
    override suspend fun overview(): Overview {
        val data = callable.call("getStats", emptyMap())
        return Overview(data.number("learnedCount"), data.number("studyStreak"))
    }

    override suspend fun chart(to: LocalDate, from: LocalDate): List<ChartDay> =
        rows("getChart", from, to).map { ChartDay(it.date("dayKey"), it.number("learnedCount")) }

    override suspend fun heatmap(to: LocalDate): List<HeatmapDay> =
        rows("getHeatmap", to.minusDays(364), to).map { HeatmapDay(it.date("dayKey"), it.number("totalCount")) }

    override suspend fun day(date: LocalDate): DayActivity? {
        val data = callable.callNullable("getDayActivity", mapOf("dayKey" to date.toString())) ?: return null
        return DayActivity(
            data.number("totalCount"),
            data.number("flashcardCount"),
            data.number("srsCount"),
            data.number("matchCount"),
            data.number("listenCount"),
            (data["survivalCount"] as? Number)?.toInt() ?: 0,
        )
    }

    private suspend fun rows(name: String, from: LocalDate, to: LocalDate): List<Map<String, Any?>> {
        val data = callable.call(name, mapOf("from" to from.toString(), "to" to to.toString()))
        val items = data["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return items.map { it.asMap() }
    }

    private fun Map<String, Any?>.number(key: String): Int =
        (this[key] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")

    private fun Map<String, Any?>.date(key: String): LocalDate {
        val day = this[key] as? String ?: throw LearningException("INVALID_RESPONSE")
        return try {
            LocalDate.parse(day)
        } catch (_: DateTimeParseException) {
            throw LearningException("INVALID_RESPONSE")
        }
    }
}
