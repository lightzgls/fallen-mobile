package com.fallen.app

import com.fallen.app.di.LearningGraph
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.core.errors.LearningException
import java.util.UUID

/** Real Android SDK -> local callable integration. Requires the documented demo-fallen seed. */
@RunWith(AndroidJUnit4::class)
class LearningBackendTest {
    @Test fun dictionarySaveStudyAndReceiptReplay() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        val store = graph.firebase()
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val page = store.search("journey")
        assertTrue(page.items.any { it.id == "journey" })
        val word = store.word("journey", page.releaseId)
        assertEquals("hành trình", word.meanings.first().text)
        val id = UUID.randomUUID().toString()
        val saved = store.save(word, id)
        assertEquals(saved.membershipVersion, store.save(word, id).membershipVersion)
        assertTrue(store.saved().items.any { it.wordId == word.id })
        val deck = store.decks().first { it.id == "travel" }
        val source = store.source(StudySource(deck.id, deck.revisionId))
        assertTrue(source.words.isNotEmpty())
        val session = store.start(source.source, "FROM_WORD", "journey", UUID.randomUUID().toString())
        assertEquals("journey", session.words.first().id)
        val rating = RatingRequest(session.id, word.id, RatingChoice.REMEMBERED, UUID.randomUUID().toString(), store.ratingContext(session.id, word.id))
        val receipt = store.rate(rating)
        assertEquals(receipt, store.rate(rating))
        val result = store.end(session.id, UUID.randomUUID().toString())
        assertEquals(1, result.rated)
        assertEquals(1, result.remembered)
        assertEquals(0, result.notRemembered)
    }
}
