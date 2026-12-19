package com.fallen.domain.model

import java.time.LocalDate

/** Pure five-level review rule shared by every local rating. */
object LocalReviewSchedule {
    private val intervals = longArrayOf(1, 3, 7, 14, 30)

    fun nextLevel(current: Int, choice: RatingChoice): Int {
        require(current in 1..5)
        return (current + if (choice == RatingChoice.REMEMBERED) 1 else -1).coerceIn(1, 5)
    }

    fun dueDate(day: LocalDate, level: Int): LocalDate {
        require(level in 1..5)
        return day.plusDays(intervals[level - 1])
    }
}
