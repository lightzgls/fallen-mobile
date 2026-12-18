package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.store.FirebaseRecommendationRepository
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.dictionary.DictionaryViewModel
import com.fallen.presentation.features.study.StudySessionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class KalaRecentSearchSmokeTest {
    @Test fun fullIndexRecommendationsUseLookupHistoryStudyTopicAndSeenMeanings() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        val owner = "kala-full-${UUID.randomUUID()}"
        val history = graph.history
        val local = graph.localLearning(owner)
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        val savedWords = withContext(Dispatchers.Main) { testSavedWords(graph.firebase(), owner) }
        val model = withContext(Dispatchers.Main) {
            DictionaryViewModel(graph.dictionary, history, speech, owner, initialQuery = null, quick = false, savedWords = savedWords)
        }
        val study = withContext(Dispatchers.Main) {
            StudySessionViewModel(savedWords, speech, owner, adaptiveFeedback = graph.adaptiveFeedback)
        }
        val historyOwner = owner
        val guestHistory = object : HistoryStore by history {
            override suspend fun recentQueries(owner: String) = history.recentQueries(historyOwner)
        }
        val repo = FirebaseRecommendationRepository(
            callable = graph.callable(), lookupHistory = guestHistory,
            learnedMeanings = { local.learnedTopicMeaningIds() },
            encounteredMeanings = { graph.adaptiveFeedback.encountered(owner) },
            activeStudyTopic = { local.lastStudyTopicId() },
        )
        val profile = LearnerProfile(selectedTopicIds = listOf("food"), level = CefrLevel.A1)
        suspend fun lookUp(query: String) {
            withContext(Dispatchers.Main) { model.setQuery(query) }
            withTimeout(30_000) {
                val finished = model.state.first { it.query == query && !it.searching }
                assertTrue("Lookup '$query' returned no words: ${finished.error}", finished.searchItems.isNotEmpty())
                while (query !in history.recentQueries(owner)) delay(25)
            }
        }
        try {
            lookUp("passport")
            lookUp("train")
            assertTrue(history.list(owner).isEmpty())

            val topic = TopicStore(context, graph.callable(), owner, local, graph.topicContent, history, graph.adaptiveFeedback)
            val lesson = topic.lesson("travel", "A1", emptyList(), signedIn = false)
            assertTrue(lesson.words.isNotEmpty())
            val pack = requireNotNull(local.offlineTopic("travel")?.pack)
            assertEquals(254_019, pack.indexedMeaningCount)
            assertTrue(pack.candidates.size > 30)
            assertTrue(pack.recentSearchOrder.isNotEmpty())
            local.startTopic("travel", lesson.releaseId, lesson.words)
            assertEquals("travel", local.lastStudyTopicId())

            val first = repo.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertEquals("travel", first.topicId)
            assertTrue(first.items.size in 1..10)
            assertTrue(first.items.all { it.level == CefrLevel.A1 })
            val lookups = history.recentQueries(owner)
            assertTrue(first.items.none { it.spelling.lowercase() in lookups })

            val seen = first.items.first().meaningId
            withTimeout(15_000) { study.state.first { !it.busy } }
            withContext(Dispatchers.Main) { study.startRecommendedSession(first) }
            assertTrue(seen in graph.adaptiveFeedback.encountered(owner))
            val next = repo.fetchSession("guest", profile, AdaptiveFeedbackSnapshot())
            assertTrue(next.items.isNotEmpty() && next.items.none { it.meaningId == seen })
        } finally {
            history.clear(owner)
            graph.adaptiveFeedback.clear(owner)
        }
    }
}
