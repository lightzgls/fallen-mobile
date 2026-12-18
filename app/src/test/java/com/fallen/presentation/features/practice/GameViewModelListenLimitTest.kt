package com.fallen.presentation.features.practice

import org.junit.Assert.assertEquals
import org.junit.Test
import com.fallen.domain.model.GameQuestion

class GameViewModelListenLimitTest {
    @Test fun maxLengthUsesSpellingLengthOrLongestAlternative() {
        val single = GameQuestion("q1", "require", emptyList(), "m1", "yêu cầu", null, "verb")
        assertEquals(7, listenAnswerMaxLength(single))

        val withAlternative = GameQuestion("q2", "color", listOf("colour"), "m2", "màu sắc", null, "noun")
        assertEquals(6, listenAnswerMaxLength(withAlternative))

        val blank = GameQuestion("q3", "", emptyList(), "m3", "", null, "")
        assertEquals(1, listenAnswerMaxLength(blank))
    }

    @Test fun clampListenAnswerEnforcesProvidedLimit() {
        assertEquals("require", clampListenAnswer("requires", 7))
        assertEquals("require", clampListenAnswer("require", 7))
        assertEquals("req", clampListenAnswer("req", 7))
        assertEquals("a".repeat(300), clampListenAnswer("a".repeat(350), 500))
    }
}
