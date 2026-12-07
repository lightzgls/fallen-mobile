package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.data.store.topicMeaningId
import com.fallen.domain.model.TopicLevel
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class KalaTopicRefillSmokeTest {
    @Test fun everyPublishedTopicContinuesWhenItsStartingLevelIsExhausted() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("kalaLocal") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "kala-refill-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        val store = TopicStore(context, LearningGraph.get(context).callable(), owner, local)
        val topics = store.topics(emptyList(), signedIn = false)
        assertEquals(18, topics.size)

        for (topic in topics) {
            val initial = store.collection(topic.id, "A1", emptyList(), signedIn = false)
            val seen = initial.words.mapTo(mutableSetOf()) { it.topicMeaningId }
            assertEquals(topic.id, 10, seen.size)
            val pack = checkNotNull(local.offlineTopic(topic.id)?.pack)
            val levels = pack.candidates.associate { it.word.topicMeaningId to it.level }
            assertTrue(topic.id, seen.all { levels[it] == TopicLevel.A1 })

            for (nextLevel in listOf(TopicLevel.A2, TopicLevel.B1)) {
                val remaining = levels.count { (id, level) -> id !in seen && level == nextLevel }
                assertEquals(topic.id, 10, remaining)
                repeat(remaining / 2) {
                    val next = store.lesson(topic.id, "A1", emptyList(), signedIn = false, excludeMeaningIds = seen)
                    assertEquals(topic.id, "A1", next.level)
                    assertEquals(topic.id, 2, next.words.size)
                    for (card in next.words) {
                        assertEquals(topic.id, nextLevel, levels[card.topicMeaningId])
                        assertTrue(topic.id, seen.add(card.topicMeaningId))
                    }
                }
            }
            assertEquals(topic.id, 30, seen.size)
            assertTrue(topic.id, store.lesson(topic.id, "A1", emptyList(), signedIn = false, excludeMeaningIds = seen).words.isEmpty())
        }
    }
}
