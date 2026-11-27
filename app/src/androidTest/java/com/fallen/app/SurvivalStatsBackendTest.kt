package com.fallen.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.presentation.features.games.SurvivalStore
import com.fallen.presentation.features.stats.StatsScreen
import com.fallen.presentation.features.stats.StatsStore
import com.fallen.presentation.theme.FallenTheme
import com.google.android.gms.tasks.Tasks
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SurvivalStatsBackendTest {
    @get:Rule val compose = createComposeRule()

    @Test fun answerCountsOnceAndAppearsInDailyActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val learning = graph.firebase()
        val stats = StatsStore(learning.callable)
        val survival = SurvivalStore(learning)
        var droppedReply = false
        val intermittent = SurvivalStore(FirebaseLearningStore(LearningCallable { name, payload ->
            val response = learning.callable.call(name, payload)
            if (name == "answerSurvival" && !droppedReply) {
                droppedReply = true
                throw LearningException("UNAVAILABLE")
            }
            response
        }, null))
        val expected = runBlocking {
            val overview = learning.callable.call("getStats", emptyMap())
            val date = LocalDate.parse(overview["asOfDay"] as String)
            val rememberedBefore = (overview["learnedCount"] as Number).toInt()
            val before = stats.day(date)
            val deck = survival.decks().first { it.id == "travel" }
            val game = survival.start(UUID.randomUUID().toString(), deck)
            val question = requireNotNull(game.question)
            val id = UUID.randomUUID().toString()
            val answer = intermittent.answer(id, game, question, 0)
            assertEquals(answer, survival.answer(id, game, question, 0))
            assertEquals(true, droppedReply)
            val activity = requireNotNull(stats.day(date))
            assertEquals((before?.survival ?: 0) + 1, activity.survival)
            assertEquals((before?.total ?: 0) + 1, activity.total)
            assertEquals(activity.total, stats.heatmap(date).last().totalCount)
            val updated = learning.callable.call("getStats", emptyMap())
            assertEquals(rememberedBefore, (updated["learnedCount"] as Number).toInt())
            date to activity.survival
        }
        compose.setContent { FallenTheme { StatsScreen(stats, expected.first) {} } }
        val label = "Sinh tồn từ vựng: ${expected.second} câu được chấm"
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }
}
