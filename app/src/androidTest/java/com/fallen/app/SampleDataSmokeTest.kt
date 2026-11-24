package com.fallen.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.debug.SampleScenarioCallable
import com.fallen.domain.model.StudySource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URL

/** Run after load-sample-data.ps1 -Profile active. Does not mutate the learning fixture. */
@RunWith(AndroidJUnit4::class)
class SampleDataSmokeTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun activeProfileMatchesBackendAndLocalVocabulary() = runBlocking {
        val graph = LearningGraph.get(context)
        assertEquals("demo-learner", graph.auth().currentUser?.uid)
        val local = graph.localLearning("demo-learner")
        assertEquals(80, local.savedCount())
        val due = local.due().items
        assertEquals(24, due.size)
        assertEquals(setOf(1, 2, 3, 4, 5), due.map { it.level }.toSet())
        val dashboard = graph.callable().call("getDashboard", emptyMap())
        assertEquals(120, (dashboard["learnedCount"] as Number).toInt())
        assertEquals(24, (dashboard["dueCount"] as Number).toInt())
        val words = local.source(StudySource()).words
        assertEquals(80, words.size)
        assertTrue(words.all { it.meanings.first().image?.startsWith("http://") == true })
        val connection = URL(words.first().meanings.first().image).openConnection()
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.getInputStream().use { assertTrue(it.read() >= 0) }
        assertTrue(graph.history.list("demo-learner").isNotEmpty())
    }

    @Test fun deterministicChatSupportsSeveralAcknowledgedTurns() = runBlocking {
        val prefs = context.getSharedPreferences("sample_scenarios", 0)
        val previous = prefs.getString("mode", "live")
        try {
            prefs.edit().putString("mode", "ai-demo").commit()
            val callable = SampleScenarioCallable(context, LearningCallable { _, _ -> error("AI fixture called network") })
            val session = callable.call("startChat", mapOf("wordSetId" to "sample-travel", "scenarioId" to "sample-cafe"))
            var version = 1
            for (index in 1..3) {
                val reply = callable.call("sendMessage", mapOf("sessionId" to session["id"], "turnId" to "t$index", "expectedVersion" to version))
                assertEquals("REPLY_READY", reply["status"])
                val ack = callable.call("acknowledgeTurn", mapOf("sessionId" to session["id"], "turnId" to "t$index", "expectedVersion" to reply["chatVersion"]))
                assertEquals(index, ack["completedTurns"])
                version = (ack["chatVersion"] as Number).toInt()
            }
            val summary = callable.call("endChat", mapOf("sessionId" to session["id"]))
            assertEquals(3, summary["completedTurns"])
            assertEquals("AVAILABLE", summary["feedbackStatus"])
        } finally { prefs.edit().putString("mode", previous).commit() }
    }

    @Test fun retryScenarioFailsOnceAndThenDelegates() = runBlocking {
        val prefs = context.getSharedPreferences("sample_scenarios", 0)
        val previous = prefs.getString("mode", "live")
        try {
            prefs.edit().putString("mode", "retry").commit()
            val callable = SampleScenarioCallable(context, LearningCallable { _, _ -> mapOf("ok" to true) })
            try { callable.call("getDashboard", emptyMap()); fail("Expected first attempt failure") }
            catch (failure: LearningException) { assertEquals("UNAVAILABLE", failure.code) }
            assertEquals(true, callable.call("getDashboard", emptyMap())["ok"])
        } finally { prefs.edit().putString("mode", previous).commit() }
    }
}
