package com.fallen.presentation.features.home

import com.fallen.domain.model.ChartDay
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TodayDashboardMathTest {
    @Test fun weeklyGrowthComparesWithTheSameDayLastWeek() {
        val today = LocalDate.of(2026, 12, 3)
        assertEquals(18, weeklyVocabularyIncrease(listOf(ChartDay(today.minusDays(7), 230), ChartDay(today, 248)), today))
    }

    @Test fun missingBaselineDoesNotInventWeeklyGrowth() {
        val today = LocalDate.of(2026, 11, 24)
        assertNull(weeklyVocabularyIncrease(listOf(ChartDay(today, 248)), today))
    }

    @Test fun unchangedCumulativeCountDoesNotCountRepeatedReviewsAsNewWords() {
        val today = LocalDate.of(2026, 11, 24)
        assertEquals(0, weeklyVocabularyIncrease(listOf(ChartDay(today.minusDays(7), 248), ChartDay(today, 248)), today))
    }

    @Test fun estimatedRecommendedMinutesScalesWithWordCount() {
        assertEquals(1, estimatedRecommendedMinutes(0))
        assertEquals(5, estimatedRecommendedMinutes(8))
        assertEquals(6, estimatedRecommendedMinutes(10))
        assertEquals(7, estimatedRecommendedMinutes(12))
    }
}
