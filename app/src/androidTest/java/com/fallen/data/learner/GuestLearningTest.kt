package com.fallen.data.learner

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.domain.model.*
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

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
}
