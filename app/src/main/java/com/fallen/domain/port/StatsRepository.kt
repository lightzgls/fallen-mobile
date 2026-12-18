package com.fallen.domain.port

import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.Dashboard
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import java.time.LocalDate

/** Learning statistics for a signed-in learner. */
internal interface StatsRepository {
    suspend fun overview(): Overview
    suspend fun chart(to: LocalDate, from: LocalDate = to.minusDays(6)): List<ChartDay>
    suspend fun heatmap(to: LocalDate): List<HeatmapDay>
    suspend fun day(date: LocalDate): DayActivity?
}

/** The Today dashboard: due and learned counts plus statistics. */
internal interface TodayRepository {
    val stats: StatsRepository
    suspend fun load(): Dashboard
    suspend fun growth(date: LocalDate): List<ChartDay>
}
