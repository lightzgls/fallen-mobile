package com.fallen.domain.model

import java.time.LocalDate

internal data class Overview(val learned: Int, val streak: Int)
internal data class ChartDay(val date: LocalDate, val learnedCount: Int)
internal data class HeatmapDay(val date: LocalDate, val totalCount: Int)
internal data class DayActivity(val total: Int, val flashcards: Int, val reviews: Int, val matches: Int, val listens: Int, val survival: Int)

/** The Today screen's numbers; [history] covers this month and at least the last week. */
internal data class Dashboard(val date: LocalDate, val due: Int, val remembered: Int, val history: List<ChartDay>)

/** Practice counted apart from flashcards. */
enum class ActivityKind { REVIEW, MATCH, LISTEN, SURVIVAL }
