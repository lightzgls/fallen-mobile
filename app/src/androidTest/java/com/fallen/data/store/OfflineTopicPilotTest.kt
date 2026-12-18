package com.fallen.data.store

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.noTopicContent
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.Word
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fallen.domain.model.topicMeaningId

class OfflineTopicPilotTest {
    @Test fun flashcardRefillCanUseALookedUpSenseFromTheRegularTopicPack() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "lookup-food-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        fun candidate(id: String, cefr: String = "A1") = mapOf(
            "wordId" to id, "meaningId" to id, "spelling" to id, "wordVersion" to 1,
            "cefr" to cefr, "scores" to mapOf("food" to 0.85),
            "meaning" to mapOf("id" to id, "text" to id),
        )
        val history = object : com.fallen.domain.port.HistoryStore {
            override suspend fun list(owner: String): List<Word> = emptyList()
            override suspend fun recentQueries(owner: String) = listOf("coffee", "dessert")
            override suspend fun record(owner: String, word: Word) = Unit
            override suspend fun clear(owner: String) = Unit
        }
        var requests = 0
        val callable = LearningCallable { name, payload ->
            assertEquals("getOfflineTopicPack", name)
            assertEquals("food", payload["topicId"])
            requests++
            val personalized = "recentQueries" in payload
            val items = if (personalized) listOf(candidate("meal"), candidate("fruit")) else {
                listOf(candidate("coffee"), candidate("dessert", "A2"), candidate("bread"))
            }
            mapOf(
                "releaseId" to "pilot",
                "indexedMeaningCount" to 100,
                "recentSearchOrder" to if (personalized) listOf("fruit", "meal") else emptyList<String>(),
                "items" to items,
            )
        }
        val store = TopicStore(context, callable, owner, local, noTopicContent(context), lookupHistory = history)
        val initial = store.lesson("food", "A1", emptyList(), signedIn = false)
        assertEquals(listOf("coffee", "fruit", "meal"), initial.words.map(Word::topicMeaningId))

        val next = store.lesson("food", "A1", emptyList(), signedIn = false, excludeMeaningIds = setOf("coffee"))
        assertEquals(listOf("fruit", "meal"), next.words.map(Word::topicMeaningId))
        assertEquals(2, requests)
    }

    @Test fun reopensOfflineAndSyncsNewCardsInOrderAfterReturningOnline() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "offline-food-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        val inventory = (1..12).associate { number ->
            val id = "food-" + number.toString().padStart(2, '0')
            id to mapOf(
                "wordId" to id, "meaningId" to id, "spelling" to id, "releaseId" to "pilot",
                "wordVersion" to 1, "meaning" to mapOf("id" to id, "text" to id),
                "scores" to mapOf("food" to (1.0 - number / 100.0)),
            )
        }
        var available = true
        var loseReply = false
        var downloads = 0
        var networkCalls = 0
        val uploaded = linkedSetOf<String>()
        val learned = linkedSetOf<String>()
        val batches = mutableListOf<List<String>>()
        val callable = LearningCallable { name, payload ->
            networkCalls++
            if (!available) throw LearningException("UNAVAILABLE")
            when (name) {
                "getOfflineTopicPack" -> {
                    downloads++
                    mapOf("releaseId" to "pilot", "items" to inventory.values.toList())
                }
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
        val online = TopicStore(context, callable, owner, local, noTopicContent(context))
        val first = online.collection("food", "A1", emptyList(), signedIn = true)
        assertEquals(10, first.words.size)
        assertEquals(1, downloads)
        val study = local.startTopic("food", first.releaseId, first.words)
        available = false
        val before = networkCalls
        for (word in study.words) {
            local.rate(RatingRequest(study.id, word.id, RatingChoice.REMEMBERED,
                UUID.randomUUID().toString(), local.ratingContext(study.id, word.id)))
        }
        val reopened = TopicStore(context, callable, owner, SQLiteLocalLearningStore(context, owner), noTopicContent(context))
        val next = reopened.lesson("food", "A1", emptyList(), signedIn = true, first.words.map { it.topicMeaningId }.toSet())
        assertEquals(listOf("food-11", "food-12"), next.words.map { it.topicMeaningId })
        val accumulated = reopened.collection("food", "A1", emptyList(), signedIn = true)
        val expected = (first.words + next.words).map { it.topicMeaningId }
        assertEquals(expected, accumulated.words.map { it.topicMeaningId })
        assertEquals(first.words.map { it.topicMeaningId }.toSet(), accumulated.learnedMeaningIds)
        assertEquals(before, networkCalls)

        available = true
        loseReply = true
        try {
            reopened.offlineSync.syncOfflineTopic("food", signedIn = true)
            error("Expected simulated dropped sync acknowledgement")
        } catch (e: LearningException) {
            assertEquals("UNAVAILABLE", e.code)
        }
        reopened.offlineSync.syncOfflineTopic("food", signedIn = true)
        reopened.offlineSync.syncOfflineTopic("food", signedIn = true)
        assertEquals(listOf(expected, expected), batches)
        assertEquals(expected, uploaded.toList())
        assertEquals(1, downloads)
        assertTrue(local.offlineTopic("food")!!.pending.isEmpty())
        assertEquals(expected, reopened.cachedOfflineCollection("food")!!.words.map { it.topicMeaningId })
    }
    @Test fun delayedTopicRecallIntroducesA2ThenB1WithoutResettingTheCollection() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "difficulty-food-" + UUID.randomUUID()
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        var day = LocalDate.now(zone).minusDays(8)
        fun atNoon(): Instant = day.atTime(12, 0).atZone(zone).toInstant()
        val local = SQLiteLocalLearningStore(context, owner, clock = ::atNoon, today = { day })
        val inventory = listOf("A1" to 18, "A2" to 8, "B1" to 5).flatMap { (level, size) ->
            (1..size).map { index ->
                val id = "$level-$index"
                mapOf("wordId" to id, "meaningId" to id, "spelling" to id, "wordVersion" to 1,
                    "cefr" to level, "scores" to mapOf("food" to (1.0 - index / 100.0)),
                    "meaning" to mapOf("id" to id, "text" to id))
            }
        }
        val store = TopicStore(context, LearningCallable { name, payload ->
            assertEquals("getOfflineTopicPack", name)
            assertEquals(true, payload["includeHarder"])
            val topic = payload["topicId"] as String
            val cards = if (topic == "travel") inventory else inventory.map { item ->
                val mappedId = "food-" + item["meaningId"]
                item + mapOf("wordId" to mappedId, "meaningId" to mappedId,
                    "meaning" to mapOf("id" to mappedId, "text" to mappedId))
            }
            mapOf("releaseId" to "pilot", "items" to cards)
        }, owner, local, noTopicContent(context))
        val other = store.collection("food", "A1", emptyList(), signedIn = false)
        val first = store.collection("travel", "A1", emptyList(), signedIn = false)
        assertEquals(10, first.words.size)
        assertTrue(first.words.all { it.id.startsWith("A1-") })

        suspend fun rateBatch(words: List<Word>) {
            val session = local.startTopic("travel", "pilot", words)
            for (word in words) local.rate(RatingRequest(session.id, word.id, RatingChoice.REMEMBERED,
                UUID.randomUUID().toString(), local.ratingContext(session.id, word.id)))
            local.end(session.id, UUID.randomUUID().toString())
        }
        suspend fun next() = store.lesson("travel", "A1", emptyList(), signedIn = false)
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
        val saved = store.cachedOfflineCollection("travel")!!
        assertEquals(first.words, saved.words.take(10))
        assertEquals(saved.words.size, saved.words.map(Word::topicMeaningId).distinct().size)
        assertTrue(local.pendingTopicStudy().any { it.topicId == "travel" && it.outcome == "REMEMBERED" })
        assertEquals(other, store.cachedOfflineCollection("food"))
        assertTrue(local.offlineTopic("food")!!.recalls.isEmpty())
    }


    @Test fun interruptedSyncOnlyResendsTheUnacknowledgedChunkAfterReopening() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "offline-partial-" + UUID.randomUUID()
        val inventory = (1..35).associate { number ->
            val id = "food-" + number.toString().padStart(2, '0')
            id to mapOf(
                "wordId" to id, "meaningId" to id, "spelling" to id, "releaseId" to "pilot",
                "wordVersion" to 1, "meaning" to mapOf("id" to id, "text" to id),
                "scores" to mapOf("food" to (1.0 - number / 100.0)),
            )
        }
        val sent = mutableListOf<List<String>>()
        val remote = linkedSetOf<String>()
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getOfflineTopicPack" -> mapOf("releaseId" to "pilot", "items" to inventory.values.toList())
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
        val store = TopicStore(context, callable, owner, SQLiteLocalLearningStore(context, owner), noTopicContent(context))
        // Once every word has been handed out, a batch is topped up with cards already collected.
        val expected = buildList {
            repeat(4) {
                addAll(store.lesson("food", "A1", emptyList(), signedIn = true).words.map(Word::topicMeaningId))
            }
        }.distinct()
        assertEquals(inventory.keys.toList(), expected)

        store.offlineSync.syncPendingTopics("food", signedIn = true)
        assertEquals(expected.take(30), remote.toList())

        val reopened = TopicStore(context, callable, owner, SQLiteLocalLearningStore(context, owner), noTopicContent(context))
        reopened.offlineSync.syncPendingTopics("food", signedIn = true)
        reopened.offlineSync.syncPendingTopics("food", signedIn = true)

        assertEquals(listOf(expected.take(30), expected.drop(30), expected.drop(30)), sent)
        assertEquals(expected, remote.toList())
        assertEquals(expected, reopened.cachedOfflineCollection("food")!!.words.map(Word::topicMeaningId))
    }
}
