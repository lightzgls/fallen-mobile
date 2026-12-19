package com.fallen.presentation.features.practice

import com.fallen.domain.model.GameQuestion
import org.junit.Assert.assertEquals
import org.junit.Test

class GameViewModelListenLimitTest {
    @Test fun maxLengthIsTheSpellingLength() {
        val single = GameQuestion("q1", "require", "m1", "yêu cầu", "verb")
        assertEquals(7, listenAnswerMaxLength(single))

        val blank = GameQuestion("q3", "", "m3", "", "")
        assertEquals(1, listenAnswerMaxLength(blank))
    }

    @Test fun clampListenAnswerEnforcesProvidedLimit() {
        assertEquals("require", clampListenAnswer("requires", 7))
        assertEquals("require", clampListenAnswer("require", 7))
        assertEquals("req", clampListenAnswer("req", 7))
        assertEquals("a".repeat(300), clampListenAnswer("a".repeat(350), 500))
    }
}
