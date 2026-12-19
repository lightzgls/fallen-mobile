package com.fallen.data.store

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.TestTopicSenses
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fallen.domain.model.topicMeaningId

class TopicStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun history(vararg queries: String) = object : HistoryStore {
        override suspend fun list(owner: String): List<Word> = emptyList()
        override suspend fun recentQueries(owner: String) = queries.toList()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }

    @Test fun refillPrefersAWordLookedUpLately() = runBlocking {
        val owner = "lookup-food-" + UUID.randomUUID()
        val content = TestTopicSenses(listOf("bread", "fruit", "meal", "coffee", "dessert")) {
            if (it == "dessert") TopicLevel.A2 else TopicLevel.A1
        }
        val store = TopicStore(UnreachableBackend(), owner, SQLiteLocalLearningStore(context, owner), content, history("coffee", "dessert"))
        val first = store.lesson("food", "A1")
        assertEquals(listOf("coffee", "bread", "fruit", "meal"), first.words.map(Word::topicMeaningId))

        val next = store.lesson("food", "A1", setOf("coffee"))
        assertEquals(listOf("bread", "fruit", "meal"), next.words.map(Word::topicMeaningId))
    }

    @Test fun reopensOfflineAndSyncsNewCardsInOrderAfterReturningOnline() = runBlocking {
        val owner = "offline-food-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        val inventory = (1..12).associate { number ->
            val id = "food-" + number.toString().padStart(2, '0')
            id to mapOf(
                "wordId" to id, "meaningId" to id, "spelling" to id, "releaseId" to TestTopicSenses.RELEASE,
                "wordVersion" to 1, "meaning" to mapOf("id" to id, "text" to id),
            )
        }
        var available = true
        var loseReply = false
        var networkCalls = 0
        val uploaded = linkedSetOf<String>()
        val learned = linkedSetOf<String>()
        val batches = mutableListOf<List<String>>()
        val callable = LearningCallable { name, payload ->
            networkCalls++
            if (!available) throw LearningException("UNAVAILABLE")
            when (name) {
                "getTopicCollection" -> mapOf(
                    "items" to uploaded.map(inventory::getValue), "total" to uploaded.size,
                    "learnedMeaningIds" to (learned intersect uploaded).toList(),
                )
                "syncOfflineTopic" -> {
                    val ids = (payload["meaningIds"] as List<*>).filterIsInstance<String>()
                    batches += ids
                    uploaded += ids
                    if (loseReply) {
                        loseReply = false
                        throw LearningException("UNAVAILABLE")
                    }
                    mapOf("meaningIds" to ids)
                }
                "recordTopicStudy" -> {
                    val attempts = (payload["attempts"] as List<*>).map { it as Map<*, *> }
                    assertEquals(10, attempts.size)
                    learned += attempts.map { it["meaningId"] as String }
                    mapOf("learned" to attempts.size)
                }
                else -> error("Unexpected request: " + name)
            }
        }
        val online = TopicStore(callable, owner, local, TestTopicSenses(inventory.keys.toList()))
        val first = online.collection("food", "A1")
        assertEquals(10, first.words.size)
        val study = local.startTopic("food", first.releaseId, first.words)
        available = false
        val before = networkCalls
        for (word in study.words) {
            local.rate(RatingRequest(study.id, word.id, RatingChoice.REMEMBERED,
                UUID.randomUUID().toString(), local.ratingContext(study.id, word.id)))
        }
        val reopened = TopicStore(callable, owner, SQLiteLocalLearningStore(context, owner), TestTopicSenses(inventory.keys.toList()))
        val next = reopened.lesson("food", "A1", first.words.map { it.topicMeaningId }.toSet())
        assertEquals(listOf("food-11", "food-12"), next.words.map { it.topicMeaningId })
        val accumulated = reopened.collection("food", "A1")
        val expected = (first.words + next.words).map { it.topicMeaningId }
        assertEquals(expected, accumulated.words.map { it.topicMeaningId })
        assertEquals(first.words.map { it.topicMeaningId }.toSet(), accumulated.learnedMeaningIds)
        assertEquals(before, networkCalls)

        available = true
        loseReply = true
        try {
            reopened.offlineSync.syncOfflineTopic("food")
            error("Expected simulated dropped sync acknowledgement")
        } catch (e: LearningException) {
            assertEquals("UNAVAILABLE", e.code)
        }
        reopened.offlineSync.syncOfflineTopic("food")
        reopened.offlineSync.syncOfflineTopic("food")
        assertEquals(listOf(expected, expected), batches)
        assertEquals(expected, uploaded.toList())
        assertTrue(local.offlineTopic("food")!!.pending.isEmpty())
        assertEquals(expected, reopened.collection("food", "A1").words.map { it.topicMeaningId })
    }

    @Test fun delayedTopicRecallIntroducesA2ThenB1WithoutResettingTheCollection() = runBlocking {
        val owner = "difficulty-food-" + UUID.randomUUID()
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        var day = LocalDate.now(zone).minusDays(8)
        fun atNoon(): Instant = day.atTime(12, 0).atZone(zone).toInstant()
        val local = SQLiteLocalLearningStore(context, owner, clock = ::atNoon, today = { day })
        val ids = listOf("A1" to 18, "A2" to 8, "B1" to 5).flatMap { (level, size) -> (1..size).map { "$level-$it" } }
        val store = TopicStore(UnreachableBackend(), owner, local, TestTopicSenses(ids, LearningTopic("travel", "Đi lại")) { TopicLevel.valueOf(it.take(2)) })
        val other = store.collection("food", "A1")
        val first = store.collection("travel", "A1")
        assertEquals(10, first.words.size)
        assertTrue(first.words.all { it.id.startsWith("A1-") })

        suspend fun rateBatch(words: List<Word>) {
            val session = local.startTopic("travel", TestTopicSenses.RELEASE, words)
            for (word in words) local.rate(RatingRequest(session.id, word.id, RatingChoice.REMEMBERED,
                UUID.randomUUID().toString(), local.ratingContext(session.id, word.id)))
            local.end(session.id, UUID.randomUUID().toString())
        }
        suspend fun next() = store.lesson("travel", "A1")
        val a1 = first.words.take(3)
        rateBatch(a1)
        rateBatch(a1)
        assertTrue(local.offlineTopic("travel")!!.recalls.isEmpty())
        day = day.plusDays(1)
        rateBatch(a1)
        rateBatch(a1)
        assertEquals(3, local.offlineTopic("travel")!!.recalls.size)
        day = day.plusDays(1)
        rateBatch(a1.take(1))

        val challenge = next()
        assertEquals("A1", challenge.level)
        val a2 = challenge.words.filter { it.id.startsWith("A2-") }
        assertEquals(2, a2.size)
        rateBatch(a2)
        val thirdA2 = next().words.first { it.id.startsWith("A2-") }
        rateBatch(listOf(thirdA2))
        day = day.plusDays(1)
        rateBatch(a2 + thirdA2)
        day = day.plusDays(1)
        rateBatch(a2.take(1))

        val promoted = next()
        assertEquals("A2", promoted.level)
        assertEquals(2, promoted.words.count { it.id.startsWith("B1-") })
        val saved = store.collection("travel", "A1")
        assertEquals(first.words, saved.words.take(10))
        assertEquals(saved.words.size, saved.words.map(Word::topicMeaningId).distinct().size)
        assertTrue(local.pendingTopicStudy().any { it.topicId == "travel" && it.outcome == "REMEMBERED" })
        assertEquals(other.words, store.collection("food", "A1").words)
        assertTrue(local.offlineTopic("food")!!.recalls.isEmpty())
    }

    @Test fun interruptedSyncOnlyResendsTheUnacknowledgedChunkAfterReopening() = runBlocking {
        val owner = "offline-partial-" + UUID.randomUUID()
        val inventory = (1..35).associate { number ->
            val id = "food-" + number.toString().padStart(2, '0')
            id to mapOf(
                "wordId" to id, "meaningId" to id, "spelling" to id, "releaseId" to TestTopicSenses.RELEASE,
                "wordVersion" to 1, "meaning" to mapOf("id" to id, "text" to id),
            )
        }
        val sent = mutableListOf<List<String>>()
        val remote = linkedSetOf<String>()
        val callable = LearningCallable { name, payload ->
            when (name) {
                "syncOfflineTopic" -> {
                    val ids = (payload.getValue("meaningIds") as List<*>).filterIsInstance<String>()
                    sent += ids
                    if (sent.size == 2) throw LearningException("UNAVAILABLE")
                    remote += ids
                    mapOf("meaningIds" to ids)
                }
                "getTopicCollection" -> mapOf("items" to remote.map(inventory::getValue))
                else -> error("Unexpected request: $name")
            }
        }
        val store = TopicStore(callable, owner, SQLiteLocalLearningStore(context, owner), TestTopicSenses(inventory.keys.toList()))
        // Once every word has been handed out, a batch is topped up with cards already collected.
        val expected = buildList {
            repeat(4) {
                addAll(store.lesson("food", "A1").words.map(Word::topicMeaningId))
            }
        }.distinct()
        assertEquals(inventory.keys.toList(), expected)

        store.offlineSync.syncPendingTopics("food")
        assertEquals(expected.take(30), remote.toList())

        val reopened = TopicStore(callable, owner, SQLiteLocalLearningStore(context, owner), TestTopicSenses(inventory.keys.toList()))
        reopened.offlineSync.syncPendingTopics("food")
        reopened.offlineSync.syncPendingTopics("food")

        assertEquals(listOf(expected.take(30), expected.drop(30), expected.drop(30)), sent)
        assertEquals(expected, remote.toList())
        assertEquals(expected, reopened.collection("food", "A1").words.map(Word::topicMeaningId))
    }
}
