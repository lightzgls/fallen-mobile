package com.fallen.data.sample

import com.fallen.core.errors.LearningException
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DemoLearningStoreTest {
    private val today = LocalDate.of(2026, 11, 5)

    @Test fun previewReplacesSampleSpellingAndKeepsAliasesDecksAndReviewConsistent() = runBlocking {
        val preview = Word("converted-bank", 1, "bank", meanings = listOf(Meaning("converted-meaning", "noun", "bờ sông")))
        val store = DemoLearningStore(listOf(preview), mapOf(preview.id to listOf("banks")), "preview-release") { today }
        assertEquals(listOf(preview.id), store.search("bank").map { it.id })
        assertEquals(preview.id, store.search("banks").single().id)
        assertEquals("preview-release", store.word(preview.id)?.releaseId)
        assertTrue(store.source(StudySource("travel", "travel-r4")).words.any { it.id == preview.id })
        assertTrue(store.due().items.any { it.word.id == preview.id })
        assertTrue(store.saved().items.any { it.wordId == preview.id && it.word != null })
    }

    @Test fun fixturesHaveRichDictionaryAndPinnedDecks() = runBlocking {
        val store = DemoLearningStore { today }
        assertTrue(store.isDemo)
        val bank = checkNotNull(store.word("bank"))
        assertEquals(3, bank.meanings.size)
        assertEquals("demo-authored-v2", bank.releaseId)
        val pinned = store.source(StudySource("travel", "travel-r4"))
        assertEquals("travel-r4", pinned.source.revisionId)
        assertEquals(4, pinned.words.size)
        try {
            store.source(StudySource("travel", "old-revision"))
            fail("A requested deck revision must remain pinned")
        } catch (e: LearningException) { assertEquals("REVISION_NOT_FOUND", e.code) }
    }

    @Test fun membershipRemovalAndReadditionStartANewCycle() = runBlocking {
        var now = today
        val store = DemoLearningStore { now }
        val word = checkNotNull(store.word("reservation"))
        val first = store.save(word, "save-first")
        assertEquals(1, first.membershipVersion)
        val replay = store.save(word, "save-first")
        assertEquals(first, replay)
        store.remove(first, "remove-first")
        val second = store.save(word, "save-second")
        assertEquals(3, second.membershipVersion)
        assertFalse(store.due().items.any { it.word.id == "reservation" })
        now = today.plusDays(1)
        val restartedCycle = store.due().items.first { it.word.id == "reservation" }
        assertEquals("2026-11-06", restartedCycle.dueDate)
        assertEquals(1, restartedCycle.level)
    }

    @Test fun srsUsesVersionedCycleAndReplaysRatingExactlyOnce() = runBlocking {
        var now = today
        val store = DemoLearningStore { now }
        val session = store.startReview("review-command")
        val first = session.words.first()
        val context = store.ratingContext(session.id, first.id)
        val request = RatingRequest(session.id, first.id, RatingChoice.REMEMBERED, "event-once", context)
        val receipt = store.rate(request)
        assertEquals(receipt, store.rate(request))
        assertFalse(store.due().items.any { it.word.id == first.id })
        now = today.plusDays(3)
        val rescheduled = store.due().items.first { it.word.id == first.id }
        assertEquals(context.planVersion!! + 1, rescheduled.planVersion)
        assertEquals(2, rescheduled.level)
        assertEquals("2026-11-08", rescheduled.dueDate)
        assertTrue(store.due().items.any { it.word.id == first.id })
    }

    @Test fun commandIdCannotBeReusedForDifferentPayload() = runBlocking {
        val store = DemoLearningStore { today }
        store.save(checkNotNull(store.word("reservation")), "shared-command")
        try {
            store.save(checkNotNull(store.word("available")), "shared-command")
            fail("Command ID reuse with another payload must fail")
        } catch (e: LearningException) { assertEquals("CONFLICT", e.code) }
    }
}
