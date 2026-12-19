package com.fallen.data.game

import com.fallen.domain.model.studyDay
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.local.PreferencesFile
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4RestChoice
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4Status
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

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
        assertNull(survival.saved(V4Mode.JOURNEY).run)
        val fights = mutableListOf<Int>()
        val drafts = mutableListOf<Int>()
        val rests = mutableListOf<Int>()
        var run = survival.start(V4Mode.JOURNEY)
        repeat(400) {
            if (run.status == V4Status.WON) return@repeat
            assertNotEquals(V4Status.LOST, run.status)
            run = when {
                run.draft != null -> {
                    drafts += run.wins
                    survival.upgrade(run, run.draft!!.options.first().id)
                }
                run.rest -> {
                    rests += run.wins
                    survival.rest(run, V4RestChoice.HEAL)
                }
                run.status == V4Status.CHECKPOINT -> survival.begin(run)
                else -> {
                    if (run.encounter.number !in fights) fights += run.encounter.number
                    answer(survival.action(run, V4Action.ATTACK, canListen = false), correct = true)
                }
            }
        }
        assertEquals(V4Status.WON, run.status)
        assertEquals(12, run.wins)
        assertEquals(run.answers, run.correct)
        assertEquals((1..12).toList(), fights)
        assertEquals(listOf(0, 2, 4, 6, 8, 10), drafts)
        assertEquals(listOf(3, 6, 9), rests)
        assertEquals(true, survival.rewards(run.id)?.firstBossDefeated)

        val reopened = open()
        assertEquals(run, reopened.saved(V4Mode.JOURNEY).run)
        assertNull(reopened.saved(V4Mode.ENDLESS).run)
        close(reopened)
        assertEquals(emptyList<String>(), backend.calls.toList())
    }

    @Test fun endlessDefeatSetsTheRecordAndANewRunStartsClean() = runBlocking {
        assertEquals(0, survival.saved(V4Mode.ENDLESS).endlessRecord)
        var run = survival.start(V4Mode.ENDLESS)
        repeat(300) {
            if (run.status == V4Status.LOST) return@repeat
            run = when {
                run.draft != null -> survival.upgrade(run, run.draft!!.options.first().id)
                run.rest -> survival.rest(run, V4RestChoice.PASS)
                run.status == V4Status.CHECKPOINT -> survival.begin(run)
                // Win one encounter, then miss every answer.
                else -> answer(survival.action(run, V4Action.ATTACK, canListen = false), correct = run.wins == 0)
            }
        }
        assertEquals(V4Status.LOST, run.status)
        assertEquals(1, run.wins)
        assertEquals(true, run.endlessResult?.newRecord)
        assertEquals(1, survival.saved(V4Mode.ENDLESS).endlessRecord)
        assertEquals(run.answers, graph.stats(owner).day(studyDay())?.survival)
        val met = survival.vocabulary(run.id)
        assertTrue(met.any { it.primary })

        val next = survival.start(V4Mode.ENDLESS)
        assertNotEquals(run.id, next.id)
        assertEquals(0, next.answers)
        assertEquals(100.0, next.heroHp, 0.0)
        try {
            survival.begin(run)
            fail("A replaced run must not take another turn")
        } catch (expected: LearningException) {
            assertEquals("CONFLICT", expected.code)
        }
        assertEquals(next, survival.saved(V4Mode.ENDLESS).run)
    }

    private fun open() = LocalSurvivalRepository(
        ScriptSurvivalEngine(
            context, owner, TopicStore(backend, owner, SQLiteLocalLearningStore(context, owner), graph.topicContent),
            graph.dictionary, graph.topicContent,
        ),
        graph.stats(owner),
    )

    /** The rules run in a WebView, which belongs to the main thread. */
    private fun close(survival: LocalSurvivalRepository) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { survival.close() }

    private suspend fun answer(run: V4Run, correct: Boolean): V4Run {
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
internal fun survivalAnswer(preferences: PreferencesFile, owner: String, mode: V4Mode): Any {
    val key = if (mode == V4Mode.ENDLESS) "run:$owner" else "journey:$owner"
    val question = JSONObject(checkNotNull(preferences.string(key))).getJSONObject("question")
    return if (question.getString("kind") == "SPELLING") question.getString("solution") else question.getInt("correctChoice")
}
