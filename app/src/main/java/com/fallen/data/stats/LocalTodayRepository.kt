package com.fallen.data.stats

import com.fallen.domain.model.Dashboard
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.StatsRepository
import com.fallen.domain.port.TodayRepository
import java.time.LocalDate

/** The Today dashboard, the same for guests and accounts. */
internal class LocalTodayRepository(
    private val learning: LearningStore,
    override val stats: StatsRepository,
    private val today: () -> LocalDate,
) : TodayRepository {
    override var latest: Dashboard? = null
        private set

    override suspend fun load(): Dashboard {
        val date = today()
        val history = stats.chart(date, minOf(date.withDayOfMonth(1), date.minusDays(7)))
        return Dashboard(date, learning.due().items.size, stats.overview().learned, history).also { latest = it }
    }
}
