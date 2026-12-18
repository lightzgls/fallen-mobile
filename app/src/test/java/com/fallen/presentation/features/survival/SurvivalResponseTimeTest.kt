package com.fallen.presentation.features.survival

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SurvivalResponseTimeTest {
    @Test fun countsOnlyForegroundIntervals() {
        var now = 0L
        val timing = SurvivalResponseTime { now }
        assertNull(timing.elapsed())
        timing.resume()
        now = 300
        timing.resume()
        assertEquals(300, timing.elapsed())
        timing.pause()
        now = 3_000
        timing.pause()
        assertNull(timing.elapsed())
        timing.resume()
        now = 3_200
        assertEquals(500, timing.elapsed())
    }

    @Test fun omitsTimeBeyondTheCallableRange() {
        var now = 0L
        val timing = SurvivalResponseTime { now }
        timing.resume()
        now = 86_400_000
        assertEquals(86_400_000, timing.elapsed())
        now++
        assertNull(timing.elapsed())
    }
}
