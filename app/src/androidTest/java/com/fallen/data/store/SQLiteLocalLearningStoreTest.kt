package com.fallen.data.store

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.RemoteMembership
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SQLiteLocalLearningStoreTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val day = LocalDate.of(2026, 11, 7)
    private fun owner() = "local-learning-test-${UUID.randomUUID()}"
    private fun store(owner: String, clock: () -> LocalDate = { day }) = SQLiteLocalLearningStore(app, owner, today = clock)
    private fun entry(headword: String = "bank") = LocalDictionaryEntry(
        DictionaryDirection.ENGLISH_VIETNAMESE,
        headword,
        "/bæŋk/",
        "ngân hàng",
        "<p>A financial institution</p>",
        "A financial institution\nA river edge",
    )
    private suspend fun expectConflict(action: suspend () -> Unit) {
        try {
            action()
            fail("Expected a conflict")
        } catch (error: LearningException) {
            assertEquals("CONFLICT", error.code)
        }
    }

    @Test fun removingReviewCardsUpdatesVocabularyAndSessionTogether() = runBlocking {
        val account = owner()
        var currentDay = day
        val original = store(account) { currentDay }
        val words = ('a'..'e').map { letter -> Word("review-$letter", 1, letter.toString()) }
        val saved = words.map { original.save(it, "save-${it.id}") }
        currentDay = day.plusDays(1)
        val session = original.startReview("start-review")

        expectConflict { original.removeCurrentReviewWord(session.id, saved[2], "wrong-card") }
        expectConflict {
            original.removeCurrentReviewWord(session.id, saved[0].copy(membershipVersion = 99), "stale-version")
        }
        // The save receipt predates the review plan, so compare everything but the current review level.
        assertEquals(saved[0], original.savedWord(words[0].id)?.copy(reviewLevel = null))
        assertEquals(5, original.due().items.size)

        val afterFirst = original.removeCurrentReviewWord(session.id, saved[0], "skip-first")
        assertEquals(words.drop(1), afterFirst.words)
        val reopened = store(account) { currentDay }
        assertEquals(afterFirst, reopened.removeCurrentReviewWord(session.id, saved[0], "skip-first"))
        assertEquals(null, reopened.savedWord(words[0].id))

        val second = RatingRequest(session.id, words[1].id, RatingChoice.REMEMBERED, "rate-b", reopened.ratingContext(session.id, words[1].id))
        assertEquals(words[2].id, reopened.rate(second).nextWordId)
        assertEquals(listOf(words[1], words[3], words[4]), reopened.removeCurrentReviewWord(session.id, saved[2], "skip-middle").words)
        val fourth = RatingRequest(session.id, words[3].id, RatingChoice.NOT_REMEMBERED, "rate-d", reopened.ratingContext(session.id, words[3].id))
        assertEquals(words[4].id, reopened.rate(fourth).nextWordId)
        assertEquals(listOf(words[1], words[3]), reopened.removeCurrentReviewWord(session.id, saved[4], "skip-last").words)

        val result = reopened.end(session.id, "finish-review")
        assertEquals(2, result.planned)
        assertEquals(2, result.rated)
        assertEquals(1, result.remembered)
        assertEquals(1, result.notRemembered)
        assertEquals(0, result.unrated)
        assertEquals(listOf(words[3].id), result.forgottenWordIds)
        assertTrue(reopened.due().items.isEmpty())
        assertEquals(setOf("skip-first", "skip-middle", "skip-last"), reopened.pendingVocabulary().filterNot { it.saved }.map { it.commandId }.toSet())
    }

    @Test fun pendingOfflineRemovalSurvivesReopenAndWinsOverAnOlderCloudSnapshot() = runBlocking {
        val account = owner()
        val word = Word("canonical-bank", 1, "bank")
        val active = RemoteMembership(word.id, 1, true, word, null)
        val original = store(account)
        original.mergeVocabulary(listOf(active))
        original.remove(original.saved().items.single(), "offline-remove")

        val reopened = store(account)
        reopened.mergeVocabulary(listOf(active))
        assertEquals(0, reopened.savedCount())
        val removal = reopened.pendingVocabulary().single()
        assertEquals("offline-remove", removal.commandId)
        assertFalse(removal.saved)

        reopened.save(word, "offline-resave")
        reopened.acknowledge(removal, null)
        assertEquals("offline-resave", reopened.pendingVocabulary().single().commandId)
        reopened.mergeVocabulary(listOf(active.copy(version = 2, active = false)))
        assertEquals(word.id, reopened.saved().items.single().wordId)
    }

    @Test fun entrySnapshotAndMembershipPersistAcrossReopeningAndOwners() = runBlocking {
        val owner = owner()
        val other = owner()
        val first = store(owner)
        val imported = first.importEntry(entry())
        assertTrue(imported.id.startsWith("local:"))
        assertEquals("A financial institution\nA river edge", imported.meanings.single().text)
        val saved = first.save(imported, "save-1")
        assertEquals(1, saved.membershipVersion)
        assertTrue(first.due().items.isEmpty())

        val reopened = store(owner)
        assertEquals(entry(), reopened.originalEntry(imported.id))
        assertEquals(1, reopened.savedCount())
        assertEquals(0, store(other).savedCount())
        assertEquals(null, store(other).originalEntry(imported.id))

        reopened.remove(saved, "remove-1")
        assertEquals(0, reopened.savedCount())
        assertEquals(entry(), store(owner).originalEntry(imported.id))
        val partial = entry().copy(phonetic = "", shortMeaning = "", entryHtml = "", entryText = "")
        assertEquals(imported, store(owner).importEntry(partial))
        assertEquals(entry(), store(owner).originalEntry(imported.id))
        val resaved = store(owner).save(imported, "save-2")
        assertEquals(3, resaved.membershipVersion)
    }

    @Test fun receiptReplayAfterRestartIsStableAndMismatchedCommandConflicts() = runBlocking {
        val owner = owner()
        val first = store(owner)
        val word = first.importEntry(entry())
        val saved = first.save(word, "save-1")
        val reopened = store(owner)
        assertEquals(saved, reopened.save(word, "save-1"))
        expectConflict { reopened.save(word, "save-1", origin = "FLASHCARD") }
        reopened.remove(saved, "remove-1")
        store(owner).remove(saved, "remove-1")
        expectConflict { store(owner).remove(saved.copy(membershipVersion = 2), "remove-1") }
    }

    @Test fun flashcardProgressAndResultsSurviveRestart() = runBlocking {
        val owner = owner()
        val first = store(owner)
        val bank = first.importEntry(entry())
        val book = first.importEntry(entry("book"))
        first.save(bank, "save-bank")
        first.save(book, "save-book")
        val session = first.start(StudySource(), "START_OVER", null, "start-1")
        assertTrue(session.id.startsWith("local-session:"))
        val firstWord = session.words.first()
        val context = first.ratingContext(session.id, firstWord.id)
        val event = RatingRequest(session.id, firstWord.id, RatingChoice.REMEMBERED, "rate-1", context)
        val receipt = first.rate(event)
        assertFalse(receipt.completed)
        assertEquals(session.words[1].id, receipt.nextWordId)

        val reopened = store(owner)
        assertEquals(receipt, reopened.rate(event))
        assertEquals(session.words[1].id, reopened.source(StudySource()).nextWordId)
        val second = session.words[1]
        val secondReceipt = reopened.rate(RatingRequest(session.id, second.id, RatingChoice.NOT_REMEMBERED, "rate-2", reopened.ratingContext(session.id, second.id)))
        assertTrue(secondReceipt.completed)
        val result = store(owner).end(session.id, "end-1")
        assertEquals(2, result.planned)
        assertEquals(2, result.rated)
        assertEquals(1, result.remembered)
        assertEquals(listOf(second.id), result.forgottenWordIds)
        assertEquals(result, store(owner).end(session.id, "end-1"))
    }

    @Test fun dueClockAndStaleReviewPlansAreEnforced() = runBlocking {
        val owner = owner()
        var current = day
        val first = store(owner) { current }
        val word = first.importEntry(entry())
        val saved = first.save(word, "save-1")
        assertTrue(first.due().items.isEmpty())
        current = day.plusDays(1)
        val due = store(owner) { current }.due()
        assertEquals(1, due.items.size)
        assertEquals(1, due.items.single().level)
        val review = first.startReview("review-1")
        val competingReview = first.startReview("review-2")
        val context = first.ratingContext(review.id, word.id)
        val rating = RatingRequest(review.id, word.id, RatingChoice.REMEMBERED, "rate-1", context)
        assertTrue(first.rate(rating).completed)
        assertEquals(first.rate(rating), store(owner) { current }.rate(rating))
        val stalePlanRating = RatingRequest(
            competingReview.id,
            word.id,
            RatingChoice.REMEMBERED,
            "rate-stale-plan",
            first.ratingContext(competingReview.id, word.id),
        )
        expectConflict { first.rate(stalePlanRating) }
        assertTrue(first.due().items.isEmpty())
        current = day.plusDays(4)
        assertEquals(2, first.due().items.single().level)
        expectConflict { first.rate(rating.copy(eventId = "new-event")) }
        val removedReview = first.startReview("review-3")
        val removedRating = RatingRequest(
            removedReview.id,
            word.id,
            RatingChoice.REMEMBERED,
            "rate-after-remove",
            first.ratingContext(removedReview.id, word.id),
        )
        first.remove(saved, "remove-1")
        val resaved = first.save(word, "save-2")
        assertEquals(3, resaved.membershipVersion)
        expectConflict { first.rate(removedRating) }
    }

    @Test fun manyLargeEntryAndSessionSnapshotsRemainReadable() = runBlocking {
        val owner = owner()
        val first = store(owner)
        val longDefinition = "definition ".repeat(10_000)
        repeat(24) { index ->
            val imported = first.importEntry(
                entry("large-$index").copy(entryText = longDefinition),
            )
            first.save(imported, "save-large-$index")
        }

        val started = first.start(StudySource(), "START_OVER", null, "start-large")
        assertEquals(24, started.words.size)
        val reopened = store(owner)
        assertEquals(started, reopened.start(StudySource(), "START_OVER", null, "start-large"))
        assertEquals(24, reopened.savedCount())
        val firstWord = started.words.first()
        val request = RatingRequest(
            sessionId = started.id,
            wordId = firstWord.id,
            choice = RatingChoice.REMEMBERED,
            eventId = "rate-large",
            context = reopened.ratingContext(started.id, firstWord.id),
        )
        assertEquals(started.words[1].id, reopened.rate(request).nextWordId)
    }
}
