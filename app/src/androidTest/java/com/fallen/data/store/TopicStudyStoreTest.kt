package com.fallen.data.store

import androidx.test.platform.app.InstrumentationRegistry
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
    @Test fun runningSessionBridgesToNearestPublishedLevelAfterCurrentPoolIsExhausted() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-bridge-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val higher = (1..15).map { "nature-b1-" + it.toString().padStart(2, '0') }
        val items = (listOf("nature-a1-1" to "A1", "nature-a1-2" to "A1", "nature-a1-3" to "A1") +
            higher.map { it to "B1" }).map { (id, level) ->
            mapOf("wordId" to id, "meaningId" to id, "wordVersion" to 1, "spelling" to id,
                "cefr" to level, "scores" to mapOf("nature" to 1.0),
                "meaning" to mapOf("id" to id, "text" to id))
        }
        val store = TopicStore(context, LearningCallable { name, input ->
            assertEquals("getOfflineTopicPack", name)
            assertEquals("nature", input["topicId"])
            mapOf("releaseId" to "published", "items" to items)
        }, owner, local)

        val first = store.lesson("nature", "A1", emptyList(), signedIn = false)
        assertEquals(listOf("nature-a1-1", "nature-a1-2", "nature-a1-3"), first.words.map { it.meanings.single().id })

        val seen = first.words.mapTo(mutableSetOf()) { it.topicMeaningId }
        val bridge = store.lesson("nature", "A1", emptyList(), signedIn = false, excludeMeaningIds = seen)
        assertEquals(higher.take(10), bridge.words.map { it.topicMeaningId })
        seen += bridge.words.map { it.topicMeaningId }

        val remaining = store.lesson("nature", "A1", emptyList(), signedIn = false, excludeMeaningIds = seen)
        assertEquals(higher.drop(10), remaining.words.map { it.topicMeaningId })
    }

    @Test fun emptyRunningRefillRefreshesThePublishedPackBeforeItReportsExhaustion() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-refresh-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        var packVersion = 1
        var packRequests = 0
        fun id(number: Int) = "food-${number.toString().padStart(2, '0')}"
        fun item(number: Int) = mapOf(
            "wordId" to id(number), "meaningId" to id(number), "wordVersion" to 1,
            "spelling" to id(number), "cefr" to "A1",
            "scores" to mapOf("food" to 1.0), "meaning" to mapOf("id" to id(number), "text" to id(number)),
        )
        val store = TopicStore(context, LearningCallable { name, input ->
            assertEquals("getOfflineTopicPack", name)
            assertEquals("food", input["topicId"])
            packRequests++
            mapOf("releaseId" to "published-$packVersion", "items" to
                if (packVersion == 1) (1..3).map(::item) else (1..13).map(::item))
        }, owner, local)

        val first = store.lesson("food", "A1", emptyList(), signedIn = false)
        assertEquals(3, first.words.size)
        packVersion = 2
        val refreshed = store.lesson("food", "A1", emptyList(), signedIn = false,
            excludeMeaningIds = first.words.map { it.meanings.single().id }.toSet(), refreshPackIfEmpty = true)

        assertEquals(2, packRequests)
        assertEquals((4..13).map(::id), refreshed.words.map { it.meanings.single().id })
    }

    @Test fun returningLearnerGetsABridgeAfterLearningEveryStartingLevelWord() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-return-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val items = listOf("camp-a1-1" to "A1", "camp-a1-2" to "A1", "camp-b1-1" to "B1").map { (id, level) ->
            mapOf("wordId" to id, "meaningId" to id, "wordVersion" to 1, "spelling" to id,
                "cefr" to level, "scores" to mapOf("camping" to 1.0),
                "meaning" to mapOf("id" to id, "text" to id))
        }
        val store = TopicStore(context, LearningCallable { name, _ ->
            assertEquals("getOfflineTopicPack", name)
            mapOf("releaseId" to "published", "items" to items)
        }, owner, local)
        val first = store.lesson("camping", "A1", emptyList(), signedIn = false)
        local.updateOfflineTopic("camping") { state ->
            state.copy(learned = first.words.map { it.meanings.single().id }.toSet())
        }

        val more = store.lesson("camping", "A1", emptyList(), signedIn = false)
        assertEquals(listOf("camp-b1-1"), more.words.map { it.meanings.single().id })
    }

    @Test fun priorUnlearnedStartingLevelWordPrecedesFreshHigherLevelBridge() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-priority-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val items = listOf("home-a1-1" to "A1", "home-a1-2" to "A1", "home-b1-1" to "B1").map { (id, level) ->
            mapOf("wordId" to id, "meaningId" to id, "wordVersion" to 1, "spelling" to id,
                "cefr" to level, "scores" to mapOf("daily-life" to 1.0),
                "meaning" to mapOf("id" to id, "text" to id))
        }
        val store = TopicStore(context, LearningCallable { name, _ ->
            assertEquals("getOfflineTopicPack", name)
            mapOf("releaseId" to "published", "items" to items)
        }, owner, local)
        val first = store.lesson("daily-life", "A1", emptyList(), signedIn = false)
        local.updateOfflineTopic("daily-life") { state ->
            state.copy(learned = setOf(first.words.first().meanings.single().id))
        }

        val more = store.lesson("daily-life", "A1", emptyList(), signedIn = false)
        assertEquals(listOf("home-a1-2"), more.words.map { it.meanings.single().id })
    }

    @Test fun earlyFastLearnerTrialAppearsAfterTwoStartingLevelWordsAndStaysBounded() = runBlocking {
        suspend fun refill(streak: Int): List<String> {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val owner = "topic-fast-${UUID.randomUUID()}"
            val local = SQLiteLocalLearningStore(context, owner)
            fun id(level: String, number: Int) = "nature-$level-${number.toString().padStart(2, '0')}"
            val items = ((1..15).map { id("A1", it) to "A1" } + (1..4).map { id("A2", it) to "A2" }).map { (id, level) ->
                mapOf("wordId" to id, "meaningId" to id, "wordVersion" to 1, "spelling" to id,
                    "cefr" to level, "scores" to mapOf("nature" to 1.0),
                    "meaning" to mapOf("id" to id, "text" to id))
            }
            val store = TopicStore(context, LearningCallable { name, _ ->
                assertEquals("getOfflineTopicPack", name)
                mapOf("releaseId" to "published", "items" to items)
            }, owner, local)
            val first = store.lesson("nature", "A1", emptyList(), signedIn = false)
            assertEquals(10, first.words.size)
            assertTrue(first.words.all { it.meanings.single().id.contains("-A1-") })
            val more = store.lesson("nature", "A1", emptyList(), signedIn = false,
                excludeMeaningIds = first.words.map { it.meanings.single().id }.toSet(), earlyRememberedStreak = streak)
            assertTrue(more.words.size <= 10)
            return more.words.map { it.meanings.single().id }
        }

        val cautious = refill(streak = 0)
        assertEquals(5, cautious.size)
        assertTrue(cautious.all { "-A1-" in it })

        val fast = refill(streak = 3)
        assertEquals(6, fast.size)
        assertEquals(listOf("nature-A1-11", "nature-A1-12", "nature-A2-01"), fast.take(3))
        assertTrue(fast.drop(3).all { "-A1-" in it })

        val faster = refill(streak = 6)
        assertEquals(7, faster.size)
        assertEquals(listOf("nature-A1-11", "nature-A1-12", "nature-A2-01", "nature-A2-02"), faster.take(4))
    }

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
        }, owner, local)
        val online = store.lesson("food", "A2", listOf("food"), signedIn = true)
        val offline = TopicStore(context, LearningCallable { _, _ -> error("Unexpected network call") }, owner, local)
        val lesson = checkNotNull(offline.cachedOfflineCollection("food", "A2"))
        assertEquals(online, lesson)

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
        }, owner, reopened)
        val lesson = store.lesson("food", "A2", listOf("food"), signedIn = true)
        val session = local.startTopic("food", lesson.releaseId, lesson.words)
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
        assertEquals(lesson.words, store.cachedOfflineCollection("food", "A2")?.words)
        assertEquals(1, reopened.pendingTopicStudy().size)
        store.offlineSync.syncStudy()
        assertTrue(reopened.pendingTopicStudy().isEmpty())
    }
}
