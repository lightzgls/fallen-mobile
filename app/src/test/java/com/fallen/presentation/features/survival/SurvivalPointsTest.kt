package com.fallen.presentation.features.survival

import org.junit.Assert.assertEquals
import org.junit.Test

class SurvivalPointsTest {
    @Test fun separatesPositiveFractionalValuesFromZero() {
        assertEquals("0", survivalPoints(0.0))
        assertEquals("0,2", survivalPoints(0.2))
        assertEquals("4,08", survivalPoints(4.08))
        assertEquals("4", survivalPoints(4.0))
        assertEquals("<0,01", survivalPoints(0.003))
    }
}
