package com.fallen.data.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MisspellingsTest {
    @Test fun coversEveryKindOfSingleSlip() {
        val swapped = LocalDictionary.misspellings("recieve")
        assertTrue("receive" in swapped)
        assertTrue("beautiful" in LocalDictionary.misspellings("beatiful"))
        assertTrue("book" in LocalDictionary.misspellings("boook"))
        assertTrue("cat" in LocalDictionary.misspellings("cot"))
        assertTrue("recieve" !in swapped)
        assertEquals(swapped.size, swapped.toSet().size)
    }

    @Test fun keysMatchThePackerRules() {
        assertEquals("hạnh phúc", ContentDatabase.normalize("  Hạnh   Phúc "))
        assertEquals("hanh phuc", ContentDatabase.fold("hạnh phúc"))
        assertEquals("di dau", ContentDatabase.fold("đi đâu"))
    }
}
