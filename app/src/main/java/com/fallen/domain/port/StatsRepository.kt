package com.fallen.domain.port

import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.Dashboard
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import java.time.LocalDate

/** Learning statistics for one learner. */
internal interface StatsRepository {
    suspend fun overview(): Overview
    suspend fun chart(to: LocalDate, from: LocalDate = to.minusDays(6)): List<ChartDay>
    suspend fun heatmap(to: LocalDate): List<HeatmapDay>
    suspend fun day(date: LocalDate): DayActivity?
}

/** The Today dashboard: due and learned words, and how they grew. */
internal interface TodayRepository {
    val stats: StatsRepository

    /** The last dashboard loaded, to show at once while [load] runs again. */
    val latest: Dashboard?
    suspend fun load(): Dashboard
}

/** Counts answers given outside flashcards, such as in a game. */
internal fun interface ActivityLog {
    suspend fun add(kind: ActivityKind, answers: Int)
}
