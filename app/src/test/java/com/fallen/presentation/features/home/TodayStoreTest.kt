package com.fallen.presentation.features.home

import com.fallen.data.remote.callable.LearningCallable
import com.fallen.presentation.features.stats.ChartDay
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TodayStoreTest {
    @Test fun monthlyHistoryKeepsCumulativeTotalsAndIncludesPreviousMonthForWeeklyComparison() = runBlocking {
        val today = LocalDate.of(2026, 12, 3)
        var requested: Map<String, Any?>? = null
        val store = TodayStore(LearningCallable { name, payload ->
            assertEquals("getChart", name)
            requested = payload
            mapOf("items" to listOf(
                mapOf("dayKey" to "2026-11-26", "learnedCount" to 230),
                mapOf("dayKey" to "2026-12-03", "learnedCount" to 248),
            ))
        })
        val history = store.growth(today)
        assertEquals(mapOf("from" to "2026-11-26", "to" to "2026-12-03"), requested)
        assertEquals(listOf(230, 248), history.map { it.learnedCount })
        assertEquals(18, weeklyVocabularyIncrease(history, today))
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
