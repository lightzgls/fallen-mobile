package com.fallen.platform.widget

import com.fallen.domain.model.Meaning
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetContentTest {
    @Test fun moreMeaningsTakePriorityOverExample() {
        val word = Word("1", 1, "run", meanings = listOf(
            Meaning("1", "verb", "chạy", example = "I run."),
            Meaning("2", "noun", "lượt chạy"),
            Meaning("3", "verb", "vận hành"),
        )).toWidgetWord()
        assertEquals("Động từ · chạy", word.firstMeaning)
        assertEquals("NGHĨA KHÁC" to "Danh từ · lượt chạy\nĐộng từ · vận hành", word.additionalContent())
    }

    @Test fun singleMeaningUsesAvailableExampleAndTranslation() {
        val word = Word("1", 1, "arrival", meanings = listOf(
            Meaning("1", "noun", "sự đến nơi", examples = listOf(MeaningExample("Her arrival.", "Sự xuất hiện của cô ấy."))),
        )).toWidgetWord()
        assertEquals("Danh từ · sự đến nơi", word.firstMeaning)
        assertEquals("VÍ DỤ" to "Her arrival.\nSự xuất hiện của cô ấy.", word.additionalContent())
    }

    @Test fun absentExtraContentDoesNotProduceAnEmptySection() {
        val word = Word("1", 1, "arrival", meanings = listOf(Meaning("1", "other", "sự đến nơi"))).toWidgetWord()
        assertEquals("sự đến nơi", word.firstMeaning)
        assertNull(word.additionalContent())
    }
}
