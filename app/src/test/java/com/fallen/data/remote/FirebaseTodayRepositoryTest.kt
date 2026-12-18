package com.fallen.data.remote

import com.fallen.data.remote.callable.LearningCallable
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FirebaseTodayRepositoryTest {
    @Test fun growthAsksForTheMonthAndTheWeekBefore() = runBlocking {
        val today = LocalDate.of(2026, 12, 3)
        var requested: Map<String, Any?>? = null
        val store = FirebaseTodayRepository(LearningCallable { name, payload ->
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
    }
}
