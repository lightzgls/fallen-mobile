package com.fallen.data.learner

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.port.HistoryStore
import com.fallen.testing.TestTopicSenses
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
        val store = TopicStore(owner, SQLiteLocalLearningStore(context, owner), content, history("coffee", "dessert"))
        val first = store.lesson("food", "A1")
        assertEquals(listOf("coffee", "bread", "fruit", "meal"), first.words.map(Word::topicMeaningId))

        val next = store.lesson("food", "A1", setOf("coffee"))
        assertEquals(listOf("bread", "fruit", "meal"), next.words.map(Word::topicMeaningId))
    }

    @Test fun wordsTheContentNoLongerFilesUnderTheTopicMakeRoomForNewOnesButLearnedWordsStay() = runBlocking {
        val owner = "renewed-food-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        val old = TopicStore(owner, local, TestTopicSenses(listOf("able", "act", "add", "bread"))).collection("food", "A1")
        val studied = old.words.first { it.id == "act" }
        val session = local.startTopic("food", TestTopicSenses.RELEASE, listOf(studied))
        local.rate(RatingRequest(session.id, studied.id, RatingChoice.REMEMBERED,
            UUID.randomUUID().toString(), local.ratingContext(session.id, studied.id)))
        local.end(session.id, UUID.randomUUID().toString())

        val content = TestTopicSenses(listOf("bread", "rice", "milk"), offTopic = setOf("able", "act", "add"))
        val store = TopicStore(owner, local, content)
        assertEquals(listOf("rice", "milk", "act", "bread"), store.collection("food", "A1").words.map(Word::topicMeaningId))
        assertEquals(store.collection("food", "A1").words, TopicStore(owner, local, content).collection("food", "A1").words)
    }

    @Test fun delayedTopicRecallIntroducesA2ThenB1WithoutResettingTheCollection() = runBlocking {
        val owner = "difficulty-food-" + UUID.randomUUID()
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        var day = LocalDate.now(zone).minusDays(8)
        fun atNoon(): Instant = day.atTime(12, 0).atZone(zone).toInstant()
        val local = SQLiteLocalLearningStore(context, owner, clock = ::atNoon, today = { day })
        val ids = listOf("A1" to 18, "A2" to 8, "B1" to 5).flatMap { (level, size) -> (1..size).map { "$level-$it" } }
        val store = TopicStore(owner, local, TestTopicSenses(ids, LearningTopic("travel", "Đi lại")) { TopicLevel.valueOf(it.take(2)) })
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
        assertEquals(other.words, store.collection("food", "A1").words)
        assertTrue(local.offlineTopic("food")!!.recalls.isEmpty())
    }
}
