package com.fallen.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LocalReviewScheduleTest {
    private val day = LocalDate.of(2026, 11, 7)

    @Test fun everyLevelHasItsSpecifiedInterval() {
        val intervals = listOf(1L, 3L, 7L, 14L, 30L)
        for (level in 1..5) {
            assertEquals(day.plusDays(intervals[level - 1]), LocalReviewSchedule.dueDate(day, level))
        }
    }

    @Test fun rememberingAndForgettingMoveOneLevelAndClampAtBoundaries() {
        for (level in 1..5) {
            assertEquals((level + 1).coerceAtMost(5), LocalReviewSchedule.nextLevel(level, RatingChoice.REMEMBERED))
            assertEquals((level - 1).coerceAtLeast(1), LocalReviewSchedule.nextLevel(level, RatingChoice.NOT_REMEMBERED))
        }
    }

    @Test fun invalidStoredLevelsAreRejected() {
        for (level in listOf(0, 6, -1)) {
            assertThrows(IllegalArgumentException::class.java) { LocalReviewSchedule.dueDate(day, level) }
            assertThrows(IllegalArgumentException::class.java) { LocalReviewSchedule.nextLevel(level, RatingChoice.REMEMBERED) }
        }
    }
}
