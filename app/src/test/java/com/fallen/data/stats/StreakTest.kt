package com.fallen.data.stats

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StreakTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun streakOf(vararg daysAgo: Long) = streak(daysAgo.map { today.minusDays(it).toString() }.toSet(), today)

    @Test fun countsDaysInARow() {
        assertEquals(0, streakOf())
        assertEquals(1, streakOf(0))
        assertEquals(3, streakOf(0, 1, 2, 4))
    }

    @Test fun aDayNotPractisedYetKeepsTheStreak() {
        assertEquals(2, streakOf(1, 2))
        assertEquals(0, streakOf(2, 3))
    }
}
