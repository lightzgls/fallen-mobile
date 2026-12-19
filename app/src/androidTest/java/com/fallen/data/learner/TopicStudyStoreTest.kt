package com.fallen.data.learner

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.content.TopicSenses
import com.fallen.data.database.OfflineTopicCandidate
import com.fallen.data.database.OfflineTopicPack
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicStudyStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val owner = "topic-test-${UUID.randomUUID()}"
    private val local = SQLiteLocalLearningStore(context, owner)

    /** Two meanings of one word, "meal". */
    private val meals = object : TopicSenses {
        override suspend fun topics() = listOf(LearningTopic("food", "Ăn uống"))
        override suspend fun topicsOf(queries: List<String>) = emptyList<String>()
        override suspend fun pack(topic: String, queries: List<String>, excluded: Set<String>) = OfflineTopicPack(
            "test-release",
            listOf("food" to "bữa ăn", "event" to "buổi tiệc").filter { it.first !in excluded }.map { (id, text) ->
                val word = Word("meal", 1, "meal", meanings = listOf(Meaning(id, "noun", text)), releaseId = "test-release")
                OfflineTopicCandidate(word, TopicLevel.A1)
            },
        )
        override suspend fun senses(ids: Collection<String>) = emptyMap<String, Word>()
    }

    @Test fun collectionKeepsBothMeaningsOfTheSameWordInOrder() = runBlocking {
        val store = TopicStore(owner, local, meals)
        // A batch shows one card per headword, so the second meaning of "meal" arrives in the next batch.
        val first = store.lesson("food", "A2")
        val second = store.lesson("food", "A2", setOf("food"))
        assertEquals(listOf("food"), first.words.map { it.meanings.single().id })
        assertTrue("The same spelling is not shown twice in a session", second.words.isEmpty())
        val third = store.lesson("food", "A2")
        assertEquals(listOf("event"), third.words.map { it.meanings.single().id })
        val lesson = TopicStore(owner, local, meals).collection("food", "A2")
        assertEquals(first.releaseId, lesson.releaseId)
        assertEquals(first.words + third.words, lesson.words)

        val session = local.startTopic("food", lesson.releaseId, lesson.words)
        assertEquals(listOf("food", "event"), session.words.map { it.meanings.single().id })
        session.words.forEach { word ->
            val request = RatingRequest(session.id, word.id, RatingChoice.REMEMBERED, UUID.randomUUID().toString(),
                local.ratingContext(session.id, word.id))
            val receipt = local.rate(request)
            assertEquals(receipt, local.rate(request))
        }
        val result = local.end(session.id, UUID.randomUUID().toString())
        assertEquals(2, result.rated)
        assertTrue(local.due().items.isEmpty())
    }
}
