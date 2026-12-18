package com.fallen.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.GuestProgressTransfer
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.*
import com.fallen.presentation.features.games.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID
import com.fallen.data.game.LocalGameRepository

@RunWith(AndroidJUnit4::class)
class GuestLearningTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val words = (1..5).map { Word("guest-test-$it", 1, "word$it", meanings = listOf(Meaning("m$it", "noun", "meaning $it"))) }

    @Test fun guestCanResumeDeckAndKeepLearningWhenAdoptedByAccount() = runBlocking {
        val guestOwner = "guest-test-${UUID.randomUUID()}"
        val accountOwner = "account-test-${UUID.randomUUID()}"
        val source = StudySource("test-deck", "r1")
        val guest = SQLiteLocalLearningStore(context, guestOwner)
        guest.cacheDeck(SourceContent(source, words))
        val session = guest.start(source, "START_OVER", null, "start")
        assertEquals(source, session.source)
        guest.rate(RatingRequest(session.id, words[0].id, RatingChoice.REMEMBERED, "rating", guest.ratingContext(session.id, words[0].id)))
        guest.save(words[0], "save")
        val reopened = SQLiteLocalLearningStore(context, guestOwner)
        assertEquals(words[1].id, reopened.source(source).nextWordId)
        assertEquals(1, reopened.learnedCount())
        guest.rate(RatingRequest(session.id, words[1].id, RatingChoice.NOT_REMEMBERED, "forgotten", guest.ratingContext(session.id, words[1].id)))
        assertEquals(words[1], reopened.saved().items.first { it.wordId == words[1].id }.word)
        assertEquals(2, reopened.savedCount())
        val account = SQLiteLocalLearningStore(context, accountOwner)
        account.adoptGuestVocabularyFrom(guestOwner)
        assertEquals(2, account.savedCount())
        assertEquals(1, account.learnedCount())
        assertEquals(words[2].id, account.source(source).nextWordId)
        assertEquals(0, reopened.savedCount())
        account.adoptGuestVocabularyFrom(guestOwner)
        assertEquals(2, account.savedCount())
        LocalLearningDatabase(context).removeOwner(guestOwner)
        LocalLearningDatabase(context).removeOwner(accountOwner)
    }

    @Test fun guestSrsWorksWithoutAnyAccountAndPersistsRatings() = runBlocking {
        val owner = "srs-guest-${UUID.randomUUID()}"
        var day = LocalDate.of(2026, 11, 25)
        val guest = SQLiteLocalLearningStore(context, owner) { day }
        guest.save(words.first(), "save")
        day = day.plusDays(1)
        val session = guest.startReview("review")
        guest.rate(RatingRequest(session.id, words[0].id, RatingChoice.REMEMBERED, "rate", guest.ratingContext(session.id, words[0].id)))
        val result = guest.end(session.id, "end")
        assertEquals(1, result.remembered)
        assertTrue(guest.due().items.isEmpty())
        assertEquals(1, SQLiteLocalLearningStore(context, owner) { day }.learnedCount())
        LocalLearningDatabase(context).removeOwner(owner)
    }

    @Test fun savingCurrentFlashcardDoesNotInterruptGuestStudy() = runBlocking {
        val owner = "save-guest-${UUID.randomUUID()}"
        val guest = SQLiteLocalLearningStore(context, owner)
        val source = StudySource("test-deck", "r1")
        guest.cacheDeck(SourceContent(source, words))
        val session = guest.start(source, "START_OVER", null, "start")
        guest.save(words[0], "save", "FLASHCARD", session.id)
        guest.rate(RatingRequest(session.id, words[0].id, RatingChoice.REMEMBERED, "rate", guest.ratingContext(session.id, words[0].id)))
        assertEquals(words[1].id, guest.source(source).nextWordId)
        assertEquals(1, guest.savedCount())
        LocalLearningDatabase(context).removeOwner(owner)
    }

    @Test fun guestGameGradesFirstAnswersAndDoesNotDuplicateRetriedResults() = runBlocking {
        val owner = "game-guest-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(context, owner)
        words.forEachIndexed { i, word -> local.save(word, "save-$i") }
        val prefs = "game-test-${UUID.randomUUID()}"
        val game = LocalGameRepository(context, local, prefs)
        val session = game.start("start", GameMode.MATCH_MEANINGS, null, null)
        val first = session.round.questions.take(4).mapIndexed { i, question -> mapOf<String, Any?>(
            "firstOrder" to i + 1, "hintLevel" to 0,
            "answer" to mapOf("questionId" to question.id, "selectedMeaningId" to if (i < 3) question.meaningId else "wrong")) }
        val saved = game.save("save-round", session, "STOP_AND_SAVE", first, emptyList())
        assertEquals(saved, game.save("save-round", session, "STOP_AND_SAVE", first, emptyList()))
        val result = game.end("end", saved, false)
        assertEquals(3, result.correct)
        assertEquals(1, result.incorrect)
        assertEquals(1, result.unanswered)
        assertEquals(75, result.accuracy)
        assertEquals(result, game.end("end", saved, false))
        context.getSharedPreferences(prefs, 0).edit().clear().commit()
        LocalLearningDatabase(context).removeOwner(owner)
    }

    @Test fun accountImportSurvivesRestartAndOnlyFlushesForItsOwner() = runBlocking {
        val guestOwner = "transfer-guest-${UUID.randomUUID()}"
        val accountOwner = "transfer-account-${UUID.randomUUID()}"
        val prefs = "transfer-${UUID.randomUUID()}"
        val guest = SQLiteLocalLearningStore(context, guestOwner)
        val account = SQLiteLocalLearningStore(context, accountOwner)
        val source = StudySource("test-deck", "r1")
        guest.cacheDeck(SourceContent(source, words))
        val session = guest.start(source, "START_OVER", null, "start")
        guest.rate(RatingRequest(session.id, words[0].id, RatingChoice.REMEMBERED, "rating", guest.ratingContext(session.id, words[0].id)))
        val requests = mutableListOf<Map<String, Any?>>()
        var offline = true
        val callable = LearningCallable { name, payload ->
            if (name == "importGuestProgress") requests += payload
            if (offline) throw LearningException("UNAVAILABLE")
            mapOf("importedWords" to 1)
        }
        fun transfer() = GuestProgressTransfer(context, guest, { account }, callable, guestOwner, prefs)
        transfer().adopt(accountOwner)
        assertEquals(1, account.learnedCount())
        assertEquals(0, guest.learnedCount())
        assertFalse(transfer().flush("another-account"))
        assertTrue(requests.isEmpty())
        try { transfer().flush(accountOwner); fail("Expected offline failure") } catch (_: LearningException) { }
        offline = false
        assertTrue(transfer().flush(accountOwner))
        assertEquals(requests.first(), requests.last())
        assertFalse(transfer().flush(accountOwner))
        context.getSharedPreferences(prefs, 0).edit().clear().commit()
        LocalLearningDatabase(context).removeOwner(guestOwner)
        LocalLearningDatabase(context).removeOwner(accountOwner)
    }
}
