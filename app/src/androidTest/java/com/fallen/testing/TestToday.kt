package com.fallen.testing

import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.Dashboard
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import com.fallen.domain.port.StatsRepository
import com.fallen.domain.port.TodayRepository
import java.time.LocalDate

internal class TestStats(
    private val learned: Int = 0,
    private val streak: Int = 0,
    private val days: Map<LocalDate, DayActivity> = emptyMap(),
) : StatsRepository {
    override suspend fun overview() = Overview(learned, streak)
    override suspend fun chart(to: LocalDate, from: LocalDate) = dates(from, to).map { ChartDay(it, learned) }
    override suspend fun heatmap(to: LocalDate) =
        if (days.isEmpty()) emptyList() else dates(to.minusDays(364), to).map { HeatmapDay(it, days[it]?.total ?: 0) }
    override suspend fun day(date: LocalDate) = days[date]
    private fun dates(from: LocalDate, to: LocalDate) = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
}

internal class TestToday(private val dashboard: Dashboard, override val stats: StatsRepository = TestStats()) : TodayRepository {
    var loads = 0
    override var latest: Dashboard? = null
    override suspend fun load(): Dashboard {
        loads++
        return dashboard.also { latest = it }
    }
}
