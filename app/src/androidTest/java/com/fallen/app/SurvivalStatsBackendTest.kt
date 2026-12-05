package com.fallen.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import java.time.format.DateTimeFormatter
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
        val (date, rememberedBefore, before) = runBlocking {
            val overview = learning.callable.call("getStats", emptyMap())
            val date = LocalDate.parse(overview["asOfDay"] as String)
            Triple(date, (overview["learnedCount"] as Number).toInt(), stats.day(date))
        }
        var showStats by mutableStateOf(true)
        compose.setContent {
            FallenTheme {
                if (showStats) StatsScreen(stats, date, showDayFirst = true) { showStats = false }
            }
        }
        val beforeLabel = if (before == null || before.total == 0) "Không có hoạt động trong ngày này."
            else survivalCount(before.survival)
        compose.waitUntil(20_000) { compose.onAllNodesWithText(beforeLabel).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithTag("statistics_screen").assertDoesNotExist()

        val expected = runBlocking {
            val deck = survival.decks().first { it.id == "travel" }
            val game = survival.start(UUID.randomUUID().toString(), deck)
            assertEquals(null, game.activityDay)
            val question = requireNotNull(game.question)
            val id = UUID.randomUUID().toString()
            val answer = intermittent.answer(id, game, question, 0)
            assertEquals(answer, survival.answer(id, game, question, 0))
            assertEquals(true, droppedReply)
            assertEquals(date, answer.game.activityDay)
            assertEquals(date, survival.stop(UUID.randomUUID().toString(), answer.game).activityDay)
            val activity = requireNotNull(stats.day(date))
            assertEquals((before?.survival ?: 0) + 1, activity.survival)
            assertEquals((before?.total ?: 0) + 1, activity.total)
            assertEquals(activity.total, stats.heatmap(date).last().totalCount)
            val updated = learning.callable.call("getStats", emptyMap())
            assertEquals(rememberedBefore, (updated["learnedCount"] as Number).toInt())
            activity
        }
        compose.runOnIdle { showStats = true }
        val label = survivalCount(expected.survival)
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).assertIsDisplayed()
        val heatmapTile = "${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}, ${expected.total} hoạt động"
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription(heatmapTile).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(heatmapTile).performScrollTo().assertIsSelected()
    }

    private fun survivalCount(count: Int) = "Sinh tồn từ vựng: $count câu được chấm"
}
