package com.fallen.data.game

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.data.preferences.PreferencesFile
import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRestChoice
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.model.studyDay
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Plays whole Survival runs with the rules that ship in the app, while the backend is down. */
class LocalSurvivalRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph = LearningGraph.get(context)
    private val owner = "survival-" + UUID.randomUUID()
    private val backend = UnreachableBackend()
    private val preferences = PreferencesFile.get(context, "endless_offline")
    private val survival = open()

    @After fun removeOwner() = runBlocking {
        close(survival)
        preferences.edit { listOf("run", "journey", "record", "journeyBoss").forEach { remove("$it:$owner") } }
        LocalLearningDatabase(context).removeOwner(owner)
    }

    @Test fun journeyIsWonWithoutTheBackend() = runBlocking {
        assertNull(survival.saved(SurvivalMode.JOURNEY).run)
        val fights = mutableListOf<Int>()
        val drafts = mutableListOf<Int>()
        val rests = mutableListOf<Int>()
        var run = survival.start(SurvivalMode.JOURNEY)
        repeat(400) {
            if (run.status == SurvivalStatus.WON) return@repeat
            assertNotEquals(SurvivalStatus.LOST, run.status)
            run = when {
                run.draft != null -> {
                    drafts += run.wins
                    survival.upgrade(run, run.draft!!.options.first().id)
                }
                run.rest -> {
                    rests += run.wins
                    survival.rest(run, SurvivalRestChoice.HEAL)
                }
                run.status == SurvivalStatus.CHECKPOINT -> survival.begin(run)
                else -> {
                    if (run.encounter.number !in fights) fights += run.encounter.number
                    answer(survival.action(run, SurvivalAction.ATTACK, canListen = false), correct = true)
                }
            }
        }
        assertEquals(SurvivalStatus.WON, run.status)
        assertEquals(12, run.wins)
        assertEquals(run.answers, run.correct)
        assertEquals((1..12).toList(), fights)
        assertEquals(listOf(0, 2, 4, 6, 8, 10), drafts)
        assertEquals(listOf(3, 6, 9), rests)
        assertEquals(true, survival.rewards(run.id)?.firstBossDefeated)

        val reopened = open()
        assertEquals(run, reopened.saved(SurvivalMode.JOURNEY).run)
        assertNull(reopened.saved(SurvivalMode.ENDLESS).run)
        close(reopened)
        assertEquals(emptyList<String>(), backend.calls.toList())
    }

    @Test fun endlessDefeatSetsTheRecordAndANewRunStartsClean() = runBlocking {
        assertEquals(0, survival.saved(SurvivalMode.ENDLESS).endlessRecord)
        var run = survival.start(SurvivalMode.ENDLESS)
        repeat(300) {
            if (run.status == SurvivalStatus.LOST) return@repeat
            run = when {
                run.draft != null -> survival.upgrade(run, run.draft!!.options.first().id)
                run.rest -> survival.rest(run, SurvivalRestChoice.PASS)
                run.status == SurvivalStatus.CHECKPOINT -> survival.begin(run)
                // Win one encounter, then miss every answer.
                else -> answer(survival.action(run, SurvivalAction.ATTACK, canListen = false), correct = run.wins == 0)
            }
        }
        assertEquals(SurvivalStatus.LOST, run.status)
        assertEquals(1, run.wins)
        assertEquals(true, run.endlessResult?.newRecord)
        assertEquals(1, survival.saved(SurvivalMode.ENDLESS).endlessRecord)
        assertEquals(run.answers, graph.stats(owner).day(studyDay())?.survival)
        val met = survival.vocabulary(run.id)
        assertTrue(met.any { it.primary })

        val next = survival.start(SurvivalMode.ENDLESS)
        assertNotEquals(run.id, next.id)
        assertEquals(0, next.answers)
        assertEquals(100.0, next.heroHp, 0.0)
        try {
            survival.begin(run)
            fail("A replaced run must not take another turn")
        } catch (expected: LearningException) {
            assertEquals("CONFLICT", expected.code)
        }
        assertEquals(next, survival.saved(SurvivalMode.ENDLESS).run)
    }

    private fun open() = LocalSurvivalRepository(
        ScriptSurvivalEngine(
            context, owner, TopicStore(owner, SQLiteLocalLearningStore(context, owner), graph.topicContent),
            graph.dictionary, graph.topicContent,
        ),
        graph.stats(owner),
    )

    /** The rules run in a WebView, which belongs to the main thread. */
    private fun close(survival: LocalSurvivalRepository) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { survival.close() }

    private suspend fun answer(run: SurvivalRun, correct: Boolean): SurvivalRun {
        val question = checkNotNull(run.question)
        val choice = survivalAnswer(preferences, owner, run.mode)
        assertEquals(run, survival.saved(run.mode).run)
        val given: Any = when {
            correct -> choice
            choice is Int -> (choice + 1) % question.options.size
            else -> (choice as String).reversed().let { if (it == choice) "${choice.drop(1)}${choice.first()}" else it }
        }
        return survival.answer(run, question.id, given).also { assertEquals(correct, it.feedback?.correct) }
    }
}

/** The right answer to the question waiting in the saved run: an option's index, or the word to spell. */
internal fun survivalAnswer(preferences: PreferencesFile, owner: String, mode: SurvivalMode): Any {
    val key = if (mode == SurvivalMode.ENDLESS) "run:$owner" else "journey:$owner"
    val question = JSONObject(checkNotNull(preferences.string(key))).getJSONObject("question")
    return if (question.getString("kind") == "SPELLING") question.getString("solution") else question.getInt("correctChoice")
}
