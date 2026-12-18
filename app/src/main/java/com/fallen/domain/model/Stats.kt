package com.fallen.domain.model

import java.time.LocalDate

internal data class Overview(val learned: Int, val streak: Int)
internal data class ChartDay(val date: LocalDate, val learnedCount: Int)
internal data class HeatmapDay(val date: LocalDate, val totalCount: Int)
internal data class DayActivity(val total: Int, val flashcards: Int, val reviews: Int, val matches: Int, val listens: Int, val survival: Int)
internal data class Dashboard(val date: LocalDate, val due: Int, val remembered: Int)
