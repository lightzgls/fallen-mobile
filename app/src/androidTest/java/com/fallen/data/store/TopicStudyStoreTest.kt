package com.fallen.data.store

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.noTopicContent
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TopicStudyStoreTest {
    @Test fun cachedLessonKeepsBothMeaningsOfTheSameWordInOrder() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-test-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val store = TopicStore(context, LearningCallable { name, input ->
            assertEquals("getOfflineTopicPack", name)
            assertEquals("food", input["topicId"])
            assertEquals(true, input["includeHarder"])
            mapOf("releaseId" to "test-release", "cefrLevel" to "A2", "items" to
                listOf("food" to "bữa ăn", "event" to "buổi tiệc").map { (meaningId, text) ->
                    mapOf("wordId" to "meal", "spelling" to "meal", "wordVersion" to 1,
                        "meaningId" to meaningId, "scores" to mapOf("food" to if (meaningId == "food") 0.9 else 0.8),
                        "meaning" to mapOf("id" to meaningId, "text" to text))
                })
        }, owner, local, noTopicContent(context))
        // A batch shows one card per headword, so the second meaning of "meal" arrives in the next batch.
        val first = store.lesson("food", "A2", listOf("food"), signedIn = true)
        val second = store.lesson("food", "A2", listOf("food"), signedIn = true)
        assertEquals(listOf("food"), first.words.map { it.meanings.single().id })
        assertEquals(listOf("event"), second.words.map { it.meanings.single().id })
        val offline = TopicStore(context, LearningCallable { _, _ -> error("Unexpected network call") }, owner, local, noTopicContent(context))
        val lesson = checkNotNull(offline.cachedOfflineCollection("food", "A2"))
        assertEquals(first.releaseId, lesson.releaseId)
        assertEquals(first.words + second.words, lesson.words)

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

    @Test fun refreshedLessonUploadsRememberedMeaningAndRetriesWithOriginalPayload() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-test-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        fun topicItem(meaningId: String) = mapOf(
            "wordId" to "meal", "spelling" to "meal", "wordVersion" to 1,
            "meaningId" to meaningId, "meaning" to mapOf("id" to meaningId, "text" to meaningId),
        )
        var firstAttempt: Map<String, Any?>? = null
        val reopened = SQLiteLocalLearningStore(context, owner)
        val store = TopicStore(context, LearningCallable { name, input ->
            when (name) {
                "recordTopicStudy" -> {
                    assertEquals("food", input["topicId"])
                    assertEquals("test-release", input["releaseId"])
                    val attempts = input["attempts"] as List<*>
                    assertEquals(1, attempts.size)
                    val attempt = attempts.single() as Map<*, *>
                    assertEquals("food", attempt["meaningId"])
                    assertEquals("LEARNED", attempt["outcome"])
                    if (firstAttempt == null) {
                        firstAttempt = input
                        throw LearningException("UNAVAILABLE")
                    }
                    assertEquals(firstAttempt, input)
                    mapOf("learned" to 1)
                }
                "getOfflineTopicPack" -> {
                    assertEquals("food", input["topicId"])
                    assertEquals(true, input["includeHarder"])
                    mapOf("releaseId" to "test-release", "cefrLevel" to "A2", "items" to
                        listOf(topicItem("event"), topicItem("food"), topicItem("replacement")))
                }
                else -> error("Unexpected call: " + name)
            }
        }, owner, reopened, noTopicContent(context))
        // One card per headword in a batch: take two batches to study two meanings of "meal".
        val words = store.lesson("food", "A2", listOf("food"), signedIn = true).words +
            store.lesson("food", "A2", listOf("food"), signedIn = true).words
        assertEquals(listOf("event", "food"), words.map { it.meanings.single().id })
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
        assertEquals(words, store.cachedOfflineCollection("food", "A2")?.words)
        assertEquals(1, reopened.pendingTopicStudy().size)
        store.offlineSync.syncStudy()
        assertTrue(reopened.pendingTopicStudy().isEmpty())
    }
}
