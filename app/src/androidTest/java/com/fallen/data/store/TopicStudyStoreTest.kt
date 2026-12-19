package com.fallen.data.store

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.content.TopicSenses
import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.data.local.learning.OfflineTopicPack
import com.fallen.data.remote.callable.LearningCallable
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
import org.junit.Assert.fail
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
    }

    @Test fun collectionKeepsBothMeaningsOfTheSameWordInOrder() = runBlocking {
        val store = TopicStore(UnreachableBackend(), owner, local, meals)
        // A batch shows one card per headword, so the second meaning of "meal" arrives in the next batch.
        val first = store.lesson("food", "A2")
        val second = store.lesson("food", "A2", setOf("food"))
        assertEquals(listOf("food"), first.words.map { it.meanings.single().id })
        assertTrue("The same spelling is not shown twice in a session", second.words.isEmpty())
        val third = store.lesson("food", "A2")
        assertEquals(listOf("event"), third.words.map { it.meanings.single().id })
        val lesson = TopicStore(UnreachableBackend(), owner, local, meals).collection("food", "A2")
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

    @Test fun failedUploadIsRetriedWithTheOriginalPayload() = runBlocking {
        var firstAttempt: Map<String, Any?>? = null
        val store = TopicStore(LearningCallable { name, input ->
            assertEquals("recordTopicStudy", name)
            assertEquals("food", input["topicId"])
            assertEquals("test-release", input["releaseId"])
            val attempt = (input["attempts"] as List<*>).single() as Map<*, *>
            assertEquals("event", attempt["meaningId"])
            assertEquals("LEARNED", attempt["outcome"])
            if (firstAttempt == null) {
                firstAttempt = input
                throw LearningException("UNAVAILABLE")
            }
            assertEquals(firstAttempt, input)
            mapOf("learned" to 1)
        }, owner, local, meals)
        // One card per headword in a batch: take two batches to study two meanings of "meal".
        val words = store.lesson("food", "A2").words + store.lesson("food", "A2").words
        assertEquals(listOf("food", "event"), words.map { it.meanings.single().id })
        val session = local.startTopic("food", "test-release", words)
        val ratings = listOf(RatingChoice.NOT_REMEMBERED, RatingChoice.REMEMBERED)
        session.words.zip(ratings).forEach { (word, choice) ->
            val request = RatingRequest(session.id, word.id, choice, UUID.randomUUID().toString(),
                local.ratingContext(session.id, word.id))
            local.rate(request)
            local.rate(request)
        }

        try {
            store.offlineSync.syncStudy()
            fail("Expected sync to fail")
        } catch (error: LearningException) {
            assertEquals("UNAVAILABLE", error.code)
        }
        assertEquals(words, store.collection("food", "A2").words)
        val reopened = SQLiteLocalLearningStore(context, owner)
        assertEquals(1, reopened.pendingTopicStudy().size)
        store.offlineSync.syncStudy()
        assertTrue(reopened.pendingTopicStudy().isEmpty())
    }
}
