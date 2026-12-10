package com.fallen.data.store

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.core.errors.LearningException
import com.fallen.data.local.dictionary.PublishedDictionaryDatabase
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.RemoteMembership
import com.fallen.domain.port.RemoteReviewPlan
import java.time.Instant
import java.time.temporal.ChronoUnit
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

    @Test fun forgottenTopicWordQueuesIndependentSaveAndRecallAfterReopen() = runBlocking {
        val account = owner()
        var now = Instant.parse("2026-11-07T12:00:00Z")
        val local = SQLiteLocalLearningStore(app, account, clock = { now })
        val word = Word("bank", 1, "bank", meanings = listOf(Meaning("bank-finance", "noun", "ngân hàng")))
        val first = local.startTopic("finance", "test-release", listOf(word))
        local.rate(RatingRequest(first.id, word.id, RatingChoice.REMEMBERED, "remember-bank", local.ratingContext(first.id, word.id)))

        now = now.plus(1, ChronoUnit.DAYS)
        val next = local.startTopic("finance", "test-release", listOf(word))
        val rating = RatingRequest(next.id, word.id, RatingChoice.NOT_REMEMBERED, "forget-bank", local.ratingContext(next.id, word.id))
        local.rate(rating)

        val reopened = SQLiteLocalLearningStore(app, account, clock = { now })
        assertEquals(local.rate(rating), reopened.rate(rating))
        val recall = reopened.pendingTopicStudy().single { it.outcome == "NOT_REMEMBERED" }
        val save = reopened.pendingVocabulary().single()
        assertEquals(rating.eventId, recall.commandId)
        assertEquals(ratingCommandId("saveWord", rating.eventId), save.commandId)
        assertTrue(save.commandId != recall.commandId)
    }

    @Test fun remoteReaddInvalidatesOldReviewAndUsesNewPlan() = runBlocking {
        val local = store(owner())
        val word = Word("bank", 1, "bank")
        val original = RemoteMembership(word.id, 1, true, word, RemoteReviewPlan(3, day.toString(), 4, "old-cycle"))
        local.mergeVocabulary(listOf(original))
        val session = local.startReview("old-review")
        val rating = RatingRequest(session.id, word.id, RatingChoice.REMEMBERED, "old-rating", local.ratingContext(session.id, word.id))

        val replacement = original.copy(version = 3, plan = RemoteReviewPlan(1, day.toString(), 1, "new-cycle"))
        assertTrue(local.mergeVocabulary(listOf(replacement)))
        assertFalse(local.mergeVocabulary(listOf(replacement)))
        val due = local.due().items.single()
        assertEquals("new-cycle", due.cycleId)
        assertEquals(1, due.planVersion)
        assertTrue(due.membershipVersion > checkNotNull(rating.context.membershipVersion))
        expectConflict { local.rate(rating) }
    }

    @Test fun legacyCommandCollisionRecoversWhicheverQueueSyncedFirst() = runBlocking {
        for (firstOperation in listOf("save", "recordTopicStudy")) {
            val account = owner()
            var now = Instant.parse("2026-11-07T12:00:00Z")
            val local = SQLiteLocalLearningStore(app, account, clock = { now })
            val word = Word("bank", 1, "bank", meanings = listOf(Meaning("bank-finance", "noun", "ngân hàng")))
            suspend fun rate(choice: RatingChoice, id: String) {
                val session = local.startTopic("finance", "test-release", listOf(word))
                local.rate(RatingRequest(session.id, word.id, choice, id, local.ratingContext(session.id, word.id)))
            }
            rate(RatingChoice.REMEMBERED, "original-learning")
            now = now.plus(1, ChronoUnit.DAYS)
            rate(RatingChoice.NOT_REMEMBERED, "legacy-id")
            LocalLearningDatabase(app).transaction(account) { state ->
                state.pendingVocabulary[word.id] = state.pendingVocabulary.getValue(word.id).copy(commandId = "legacy-id")
            }
            local.save(Word("ticket", 1, "ticket"), "later-save")

            val serverCommands = mutableMapOf("legacy-id" to firstOperation)
            val callable = LearningCallable { name, input ->
                val operation = (input["action"] as? String) ?: name
                if (operation == "list") return@LearningCallable mapOf("items" to emptyList<Any>())
                val id = input.getValue("commandId") as String
                val previous = serverCommands.putIfAbsent(id, operation)
                if (previous != null && previous != operation) throw LearningException("COMMAND_REUSED")
                mapOf("savedWord" to mapOf("membershipVersion" to 1))
            }
            PublishedDictionaryDatabase(app).use { dictionary ->
                OfflineLearningSync(account, FirebaseLearningStore(callable, null), local, dictionary) { true }.updateVocabulary()
            }
            TopicStore(app, callable, account, local).offlineSync.syncStudy()

            val retriedKind = if (firstOperation == "save") "recordTopicStudy" else "saveWord"
            assertTrue(ratingCommandId(retriedKind, "legacy-id") in serverCommands)
            assertEquals("save", serverCommands["later-save"])
            assertTrue(local.pendingVocabulary().isEmpty())
            assertTrue(local.pendingTopicStudy().isEmpty())
        }
    }

    @Test fun reviewPinsTopicMeaningAfterVocabularySyncAndRestart() = runBlocking {
        val account = owner()
        var now = Instant.parse("2026-11-07T12:00:00Z")
        var today = day
        val local = SQLiteLocalLearningStore(app, account, today = { today }, clock = { now })
        val learned = Meaning("bank-finance", "noun", "ngân hàng")
        val word = Word("bank", 1, "bank", meanings = listOf(learned))
        val topic = local.startTopic("finance", "test-release", listOf(word))
        local.rate(RatingRequest(topic.id, word.id, RatingChoice.REMEMBERED, "learn-bank", local.ratingContext(topic.id, word.id)))

        now = now.plus(2, ChronoUnit.DAYS)
        today = today.plusDays(2)
        val fullWord = word.copy(meanings = listOf(Meaning("bank-river", "noun", "bờ sông"), learned))
        local.mergeVocabulary(listOf(RemoteMembership(word.id, 1, true, fullWord, RemoteReviewPlan(1, today.toString(), 1, "test-cycle"))))
        val review = local.startReview("review-bank")
        assertEquals(listOf(learned), review.words.single().meanings)

        val reopened = SQLiteLocalLearningStore(app, account, today = { today }, clock = { now })
        reopened.rate(RatingRequest(review.id, word.id, RatingChoice.REMEMBERED, "reviewed-bank", reopened.ratingContext(review.id, word.id)))
        assertEquals(learned.id, reopened.pendingTopicStudy().single { it.outcome == "REMEMBERED" }.meaningId)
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
