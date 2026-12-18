package com.fallen.presentation.features.survival

import org.junit.Assert.assertEquals
import org.junit.Test

class SurvivalV4PointsTest {
    @Test fun separatesPositiveFractionalValuesFromZero() {
        assertEquals("0", survivalV4Points(0.0))
        assertEquals("0,2", survivalV4Points(0.2))
        assertEquals("4,08", survivalV4Points(4.08))
        assertEquals("4", survivalV4Points(4.0))
        assertEquals("<0,01", survivalV4Points(0.003))
    }
}
