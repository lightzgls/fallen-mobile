package com.fallen.presentation.features.account

import com.fallen.core.errors.LearningException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordStrengthTest {
    @Test
    fun evaluatesAllPasswordStrengthLevelsAndCriteria() {
        val empty = evaluatePasswordStrength("")
        assertEquals(PasswordStrengthLevel.EMPTY, empty.level)
        assertFalse(empty.hasMinLength)

        val short = evaluatePasswordStrength("Ab1!")
        assertEquals(PasswordStrengthLevel.TOO_SHORT, short.level)
        assertFalse(short.hasMinLength)
        assertTrue(short.hasUpperAndLower)
        assertTrue(short.hasDigitOrSymbol)

        val fair = evaluatePasswordStrength("abcdef")
        assertEquals(PasswordStrengthLevel.FAIR, fair.level)
        assertTrue(fair.hasMinLength)
        assertFalse(fair.hasUpperAndLower)

        val good = evaluatePasswordStrength("Abcdef12")
        assertEquals(PasswordStrengthLevel.GOOD, good.level)
        assertTrue(good.hasUpperAndLower)
        assertTrue(good.hasDigitOrSymbol)

        val strong = evaluatePasswordStrength("Local-demo-2026!")
        assertEquals(PasswordStrengthLevel.STRONG, strong.level)
        assertEquals(4, strong.level.segments)
    }

    @Test
    fun weakPasswordErrorMessageGivesActionableGuidance() {
        val message = accountError(LearningException("ERROR_WEAK_PASSWORD"))
        assertTrue(message.contains("ít nhất 6 ký tự"))
        assertTrue(message.contains("chữ hoa"))
    }
}
