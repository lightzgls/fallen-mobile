package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.model.studyDay
import com.google.android.gms.tasks.Tasks
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app against a running Firebase Emulator with the seed of the fallEN repository. */
class LearningBackendTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph = LearningGraph.get(context)

    @Test fun aReinstalledAppGetsTheAccountsRecordsBack() = runBlocking {
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val uid = checkNotNull(graph.auth().currentUser).uid
        val word = Word("synced-${UUID.randomUUID()}", 1, "synced")
        graph.learnerSync.sync(uid)
        graph.localLearning(uid).save(word, UUID.randomUUID().toString())
        graph.stats(uid).add(ActivityKind.MATCH, 2)
        val total = graph.stats(uid).day(studyDay())?.total
        graph.learnerSync.sync(uid)

        LocalLearningDatabase(context).removeOwner(uid)
        graph.learnerSync.forget(uid)
        assertEquals(0, graph.localLearning(uid).savedCount())
        graph.learnerSync.sync(uid)
        val saved = checkNotNull(graph.localLearning(uid).savedWord(word.id))
        assertEquals(word.spelling, saved.word?.spelling)
        assertEquals(total, graph.stats(uid).day(studyDay())?.total)

        graph.localLearning(uid).remove(saved, UUID.randomUUID().toString())
        graph.learnerSync.sync(uid)
    }

    @Test fun aPublishedDeckIsDownloadedOnceAndStudiedHere() = runBlocking {
        val store = graph.learningStore("decks-${UUID.randomUUID()}")
        val deck = store.refreshDecks().first { it.id == "travel" }
        val source = StudySource(deck.id, deck.revisionId)
        assertTrue(store.source(source).words.isNotEmpty())
        assertTrue(store.downloadedDecks().any { it.id == deck.id })
    }
}
