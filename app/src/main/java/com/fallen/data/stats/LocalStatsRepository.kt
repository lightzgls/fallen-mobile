package com.fallen.data.stats

import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.local.learning.LocalLearningState
import com.fallen.data.local.learning.activityKey
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import com.fallen.domain.port.ActivityLog
import com.fallen.domain.port.StatsRepository
import java.time.LocalDate

private const val HEATMAP_DAYS = 365L

/** Statistics from one learner's own records on this device. */
internal class LocalStatsRepository(
    private val database: LocalLearningDatabase,
    private val owner: String,
    private val today: () -> LocalDate,
) : StatsRepository, ActivityLog {
    override suspend fun add(kind: ActivityKind, answers: Int) {
        if (answers <= 0) return
        val day = today().toString()
        database.increment(owner, answers, "activityDays" to day, "activityKinds" to activityKey(day, kind))
    }

    override suspend fun overview(): Overview = database.read(owner, "rememberedDays", "activityDays", "otherActivityDays") { state ->
        Overview(state.rememberedDays.size, streak(state.days().filterValues { it > 0 }.keys, today()))
    }

    /** How many words were learned by the end of each day. */
    override suspend fun chart(to: LocalDate, from: LocalDate): List<ChartDay> = database.read(owner, "rememberedDays") { state ->
        val learned = state.rememberedDays.values.sorted()
        var count = 0
        days(from, to).map { date ->
            while (count < learned.size && learned[count] <= date.toString()) count++
            ChartDay(date, count)
        }
    }

    override suspend fun heatmap(to: LocalDate): List<HeatmapDay> = database.read(owner, "activityDays", "otherActivityDays") { state ->
        val counts = state.days()
        days(to.minusDays(HEATMAP_DAYS - 1), to).map { HeatmapDay(it, counts[it.toString()] ?: 0) }
    }

    override suspend fun day(date: LocalDate): DayActivity? = database.read(
        owner, "activityDays", "activityKinds", "otherActivityDays", "otherActivityKinds",
    ) { state ->
        val total = state.days()[date.toString()] ?: return@read null
        val kinds = allDevices(state.activityKinds, state.otherActivityKinds)
        fun count(kind: ActivityKind) = kinds[activityKey(date.toString(), kind)] ?: 0
        DayActivity(
            total = total,
            flashcards = (total - ActivityKind.entries.sumOf(::count)).coerceAtLeast(0),
            reviews = count(ActivityKind.REVIEW),
            matches = count(ActivityKind.MATCH),
            listens = count(ActivityKind.LISTEN),
            survival = count(ActivityKind.SURVIVAL),
        )
    }

    private fun LocalLearningState.days() = allDevices(activityDays, otherActivityDays)

    /** Counts of this device and, by "device|day", of the learner's others, added up. */
    private fun allDevices(own: Map<String, Int>, others: Map<String, Int>): Map<String, Int> = own.toMutableMap().apply {
        others.forEach { (key, count) -> merge(key.substringAfter('|'), count, Int::plus) }
    }

    private fun days(from: LocalDate, to: LocalDate) =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
}

/** Days in a row with practice up to [today]; a day not practised yet does not break the streak. */
internal fun streak(days: Set<String>, today: LocalDate): Int {
    val last = if (today.toString() in days) today else today.minusDays(1)
    return generateSequence(last) { it.minusDays(1) }.takeWhile { it.toString() in days }.count()
}
