package com.fallen.domain.model

import com.fallen.data.remote.LearningResponseMapper
import com.fallen.presentation.features.study.StudyUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordLevelTest {
    private val word = Word("train", 1, "train", meanings = listOf(Meaning("train-noun", "noun", "tàu hỏa")))

    @Test
    fun readsEveryCefrLevelAndIgnoresUnknownValues() {
        assertEquals(WordLevel.entries, listOf("A1", "A2", "B1", "B2", "C1", "C2").map(WordLevel::parse))
        assertNull(WordLevel.parse("D1"))
        assertNull(WordLevel.parse(null))
    }

    @Test
    fun keepsTheLevelSentByTheBackend() {
        val raw = mapOf("wordId" to "train", "version" to 1, "spelling" to "train")
        assertEquals(WordLevel.C1, LearningResponseMapper.word(raw + ("cefr" to "C1")).level)
        assertNull(LearningResponseMapper.word(raw).level)
    }

    @Test
    fun recommendedWordsKeepTheirLevel() {
        val item = RecommendedWordItem(
            wordId = "train", wordVersion = 1, releaseId = "r", spelling = "train", meaningId = "train-noun",
            partOfSpeech = "noun", meaningText = "tàu hỏa", level = CefrLevel.B1,
        )
        assertEquals(WordLevel.B1, item.toWord().level)
    }

    @Test
    fun cardUsesTheStoredLevelBeforeTheLookedUpOne() {
        val state = StudyUiState(wordLevels = mapOf("train-noun" to WordLevel.B2))
        assertEquals(WordLevel.B2, state.levelOf(word))
        assertEquals(WordLevel.A1, state.levelOf(word.copy(level = WordLevel.A1)))
        assertNull(StudyUiState().levelOf(word))
    }
}
