package com.fallen.presentation.features.stats

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.asMap
import com.fallen.data.remote.callable.LearningCallable
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal data class Overview(val learned: Int, val streak: Int)
internal data class ChartDay(val date: LocalDate, val learnedCount: Int)
internal data class HeatmapDay(val date: LocalDate, val totalCount: Int)
internal data class DayActivity(val total: Int, val flashcards: Int, val reviews: Int, val matches: Int, val listens: Int, val survival: Int)

internal class StatsStore(private val callable: LearningCallable) {
    suspend fun overview(): Overview {
        val data = callable.call("getStats", emptyMap())
        return Overview(data.number("learnedCount"), data.number("studyStreak"))
    }

    suspend fun chart(to: LocalDate, from: LocalDate = to.minusDays(6)): List<ChartDay> =
        rows("getChart", from, to).map { ChartDay(it.date("dayKey"), it.number("learnedCount")) }

    suspend fun heatmap(to: LocalDate): List<HeatmapDay> =
        rows("getHeatmap", to.minusDays(364), to).map { HeatmapDay(it.date("dayKey"), it.number("totalCount")) }

    suspend fun day(date: LocalDate): DayActivity? {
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
