package com.fallen.data.sample

import com.fallen.data.sample.SampleRecommendationRepository
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleRecommendationRepositoryTest {
    private val repo = SampleRecommendationRepository(clock = { 12345L })

    @Test fun sameTopicDifferentLevelsReturnDifferentDifficultySessions() = runBlocking {
        val a1Profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A1)
        val b1Profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.B1)

        val a1Session = repo.fetchSession("u1", a1Profile)
        val b1Session = repo.fetchSession("u2", b1Profile)

        assertEquals(8, a1Session.wordCount)
        assertEquals(8, b1Session.wordCount)
        assertEquals(CefrLevel.A1, a1Session.level)
        assertEquals(CefrLevel.B1, b1Session.level)
        assertEquals(a1Session.topicId, b1Session.topicId)
        assertNotEquals(
            a1Session.items.map { it.wordId }.toSet(),
            b1Session.items.map { it.wordId }.toSet(),
        )
        assertTrue(a1Session.items.all { it.level == CefrLevel.A1 })
        assertTrue(b1Session.items.all { it.level == CefrLevel.B1 })
    }

    @Test fun sessionContainsBothIllustratedAndTextCardsWithExactMeaning() = runBlocking {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2)
        val session = repo.fetchSession("u1", profile)

        assertTrue(session.items.any { !it.image.isNullOrBlank() })
        assertTrue(session.items.any { it.image.isNullOrBlank() })

        session.items.forEach { item ->
            val word = item.toWord()
            assertEquals(1, word.meanings.size)
            assertEquals(item.meaningId, word.meanings.single().id)
            assertEquals(item.meaningText, word.meanings.single().text)
            assertEquals(item.image, word.image)
        }
    }
}
