package com.fallen.data.stats

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.Overview
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.StudySession
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class LocalStatsRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = LocalLearningDatabase(context)
    private val owner = "stats-" + UUID.randomUUID()
    private val guest = "stats-guest-" + UUID.randomUUID()
    private var day = LocalDate.of(2026, 12, 17)
    private val stats = LocalStatsRepository(database, owner) { day }

    @After fun removeOwners() = runBlocking {
        database.removeOwner(owner)
        database.removeOwner(guest)
    }

    private fun learning(owner: String) = SQLiteLocalLearningStore(
        context, owner, clock = { Instant.parse("${day}T05:00:00Z") }, today = { day },
    )

    @Test fun everyKindOfPracticeIsCountedOnItsDay() = runBlocking {
        val learning = learning(owner)
        assertNull(stats.day(day))
        assertEquals(Overview(0, 0), stats.overview())

        val suggested = learning.startRecommended(suggestion("ticket" to "travel", "bread" to "food", "lamp" to "home"))
        learning.rateAll(suggested) { if (it == "bread") RatingChoice.NOT_REMEMBERED else RatingChoice.REMEMBERED }
        stats.add(ActivityKind.MATCH, 5)
        stats.add(ActivityKind.LISTEN, 1)
        stats.add(ActivityKind.SURVIVAL, 1)
        stats.add(ActivityKind.SURVIVAL, 1)
        stats.add(ActivityKind.MATCH, 0)
        assertEquals(DayActivity(total = 11, flashcards = 3, reviews = 0, matches = 5, listens = 1, survival = 2), stats.day(day))
        assertEquals(Overview(learned = 2, streak = 1), stats.overview())
        // Each word counts for the topic it came from, and the forgotten one is due for review.
        assertEquals(setOf("ticket-1", "lamp-1"), learning.learnedTopicMeaningIds())
        assertEquals(setOf("travel", "home"), database.read(owner, "topicMemories") { state -> state.topicMemories.values.map { it.topicId }.toSet() })
        assertEquals(setOf("bread"), learning.savedWordIds())

        day = day.plusDays(1)
        val dashboard = LocalTodayRepository(learning, stats) { day }.load()
        assertEquals(1, dashboard.due)
        assertEquals(2, dashboard.remembered)
        assertEquals(LocalDate.of(2026, 12, 1), dashboard.history.first().date)
        assertEquals(listOf(0, 2, 2), dashboard.history.takeLast(3).map(ChartDay::learnedCount))
        learning.rateAll(learning.startReview("review")) { RatingChoice.REMEMBERED }
        assertEquals(DayActivity(total = 1, flashcards = 0, reviews = 1, matches = 0, listens = 0, survival = 0), stats.day(day))
        assertEquals(Overview(learned = 3, streak = 2), stats.overview())

        val heatmap = stats.heatmap(day)
        assertEquals(365, heatmap.size)
        assertEquals(listOf(0, 11, 1), heatmap.takeLast(3).map { it.totalCount })
    }

    @Test fun signingInAddsTheGuestsPractice() = runBlocking {
        LocalStatsRepository(database, guest) { day }.add(ActivityKind.MATCH, 5)
        stats.add(ActivityKind.MATCH, 2)
        stats.add(ActivityKind.LISTEN, 1)
        learning(owner).adoptGuestVocabularyFrom(guest)
        assertEquals(DayActivity(total = 8, flashcards = 0, reviews = 0, matches = 7, listens = 1, survival = 0), stats.day(day))
        assertNull(LocalStatsRepository(database, guest) { day }.day(day))
    }

    @Test fun suggestedSessionIsFinishedOnce() = runBlocking {
        val learning = learning(owner)
        val session = learning.startRecommended(suggestion("ticket" to "travel", "bread" to "food"))
        learning.rateAll(session) { RatingChoice.REMEMBERED }
        val result = learning.end(session.id, "end")
        assertEquals(2, result.remembered)
        assertEquals(0, result.unrated)
        assertNull("A suggested session does not decide what the topic list opens", learning.lastStudyTopicId())
        assertTrue(learning.savedWordIds().isEmpty())
    }

    private suspend fun SQLiteLocalLearningStore.rateAll(session: StudySession, choice: (String) -> RatingChoice) {
        for (word in session.words) {
            rate(RatingRequest(session.id, word.id, choice(word.id), UUID.randomUUID().toString(), ratingContext(session.id, word.id)))
        }
    }

    private fun suggestion(vararg words: Pair<String, String>) = RecommendedSession(
        id = "suggested", title = "", topicId = words.first().second, topicLabel = "", level = CefrLevel.A1, releaseId = "r1",
        items = words.map { (word, topic) ->
            RecommendedWordItem(
                wordId = word, wordVersion = 1, releaseId = "r1", spelling = word, meaningId = "$word-1",
                partOfSpeech = "noun", meaningText = word, level = CefrLevel.A1, topicId = topic,
            )
        },
        generatedAtMillis = 0,
    )
}
