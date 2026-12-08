package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.store.FirebaseRecommendationRepository
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.model.Word
import com.fallen.presentation.features.learning.LearningViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class KalaRecentSearchSmokeTest {
    @Test fun unOpenedSearchResultsChangeSuggestedTopicAndExcludeLearnedMeaning() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        val testOwner = "kala-recent-${UUID.randomUUID()}"
        val history = graph.history
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        val model = withContext(Dispatchers.Main) {
            LearningViewModel(
                graph.firebase(), history, speech, testOwner, initialQuery = null, quick = false,
                adaptiveFeedback = graph.adaptiveFeedback,
            )
        }
        val guestHistory = object : HistoryStore by history {
            override suspend fun recentQueries(owner: String) = history.recentQueries(testOwner)
        }
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A1)
        var excluded = emptySet<String>()
        val recommendations = FirebaseRecommendationRepository(
            callable = graph.callable(), lookupHistory = guestHistory,
            learnedMeanings = { excluded },
            encounteredMeanings = { graph.adaptiveFeedback.encountered(testOwner) },
            activeStudyTopic = { graph.localLearning(testOwner).lastStudyTopicId() },
        )
        suspend fun lookUp(query: String) {
            withContext(Dispatchers.Main) { model.setQuery(query) }
            withTimeout(10_000) {
                model.state.first { it.query == query && !it.searching && it.searchItems.isNotEmpty() }
                while (query !in history.recentQueries(testOwner)) delay(25)
            }
        }
        try {
            val baseline = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertEquals("travel", baseline.topicId)
            lookUp("bread")
            lookUp("breakfast")
            assertTrue(history.list(testOwner).isEmpty())
            val food = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertEquals("food", food.topicId)
            assertTrue(food.items.isNotEmpty() && food.items.all { it.level == CefrLevel.A1 })
            val seen = food.items.first().meaningId
            withTimeout(15_000) { model.state.first { !it.busy } }
            withContext(Dispatchers.Main) { model.startRecommendedSession(food) }
            assertEquals(seen, model.state.value.session?.words?.first()?.meanings?.single()?.id)
            assertTrue(seen in graph.adaptiveFeedback.encountered(testOwner))
            excluded = setOf(food.items.last().meaningId)
            val next = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertTrue(next.items.none { it.meaningId in excluded || it.meaningId == seen })

            val topicStore = TopicStore(context, graph.callable(), testOwner, graph.localLearning(testOwner), history)
            val initial = topicStore.lesson("food", "A1", emptyList(), signedIn = false, excludeMeaningIds = excluded)
            assertTrue(initial.words.isNotEmpty() && initial.words.none { it.meanings.single().id in excluded })
            history.clear(testOwner)
            lookUp("computer")
            lookUp("keyboard")
            val technology = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertNotEquals(food.topicId, technology.topicId)
            lookUp("bread")
            lookUp("breakfast")
            lookUp("receipt")
            lookUp("refund")
            val mixed = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            val counts = mixed.items.groupingBy { it.topicId }.eachCount()
            assertEquals(setOf("food", "technology", "shopping"), counts.keys)
            assertEquals(listOf(3, 3, 4), counts.values.sorted())
            assertEquals(10, mixed.items.map { it.wordId }.distinct().size)

            val shopping = topicStore.lesson("shopping", "A1", emptyList(), signedIn = false)
            assertTrue(shopping.words.isNotEmpty())
            val learner = graph.localLearning(testOwner)
            assertEquals(null, learner.lastStudyTopicId())
            learner.startTopic("shopping", shopping.releaseId, shopping.words)
            assertEquals("shopping", graph.localLearning(testOwner).lastStudyTopicId())
            assertEquals(null, graph.localLearning(testOwner + "-other").lastStudyTopicId())
            val anchored = recommendations.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertEquals("shopping", anchored.items.first().topicId)
            assertTrue(anchored.items.none { it.meaningId in excluded || it.meaningId == seen })
        } finally {
            history.clear(testOwner)
            graph.adaptiveFeedback.clear(testOwner)
        }
    }
}
