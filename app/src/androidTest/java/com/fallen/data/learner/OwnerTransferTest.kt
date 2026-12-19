package com.fallen.data.learner

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.TestTopicSenses
import com.fallen.data.game.SurvivalSaves
import com.fallen.data.local.LocalAdaptiveFeedbackStore
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.local.LocalRecommendedSessionCache
import com.fallen.data.local.OnboardingDraftStore
import com.fallen.data.local.PreferencesFile
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.local.room.AppDatabase
import com.fallen.data.local.room.RoomHistoryStore
import com.fallen.data.stats.LocalStatsRepository
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.AdaptiveSessionSourceType
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.SessionOutcomeRecord
import com.fallen.domain.model.Word
import com.fallen.domain.model.studyDay
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Signing in keeps what the guest did. */
class OwnerTransferTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val guest = "guest-${UUID.randomUUID()}"
    private val account = "account-${UUID.randomUUID()}"
    private val database = AppDatabase.build(context, null)
    private val learningDatabase = LocalLearningDatabase(context)
    private val history = RoomHistoryStore(database)
    private val profiles = LocalLearnerProfileStore(context)
    private val interests = OnboardingDraftStore(context)
    private val feedback = LocalAdaptiveFeedbackStore(context)
    private val survival = PreferencesFile.get(context, SurvivalSaves.FILE)
    private val transfer = OwnerTransfer(
        { SQLiteLocalLearningStore(context, it) }, history, profiles, interests, feedback, LocalRecommendedSessionCache(context), SurvivalSaves(context),
    )

    @After fun clean() = runBlocking {
        for (owner in listOf(guest, account)) {
            learningDatabase.removeOwner(owner)
            profiles.clear(owner)
            interests.clear(owner)
            feedback.clear(owner)
            SurvivalSaves(context).clear(owner)
        }
        database.close()
    }

    private fun word(id: String) = Word(id, 1, id, meanings = listOf(Meaning("m-$id", "noun", id)))
    private fun learning(owner: String) = SQLiteLocalLearningStore(context, owner)
    private fun stats(owner: String) = LocalStatsRepository(learningDatabase, owner, ::studyDay)
    private fun topics(owner: String) = TopicStore(owner, learning(owner), TestTopicSenses((1..12).map { "sense-$it" }))
    private fun outcome(id: String) = SessionOutcomeRecord(
        id, AdaptiveSessionSourceType.RECOMMENDED, "v1", completedAtMillis = 5, deliveredWordIds = listOf("w"), deliveredMeaningIds = listOf("m"),
        rememberedWordIds = listOf("w"), forgottenWordIds = emptyList(),
    )

    private suspend fun studyAsGuest() {
        learning(guest).save(word("book"), "save")
        history.record(guest, word("opened"))
        history.recordQuery(guest, "opened")
        topics(guest).lesson("food", "A1")
        stats(guest).add(ActivityKind.MATCH, 5)
        feedback.record(guest, outcome("session"))
        feedback.recordEncountered(guest, listOf("sense-1"))
        interests.save(guest, InterestDraft(selectedTopicIds = listOf("food", "home"), completed = true))
        profiles.save(guest, LearnerProfile(selectedTopicIds = listOf("food", "home"), level = CefrLevel.A2, updatedAtMillis = 9))
        survival.commit { put(SurvivalSaves.recordKey(guest), 4); put(SurvivalSaves.endlessKey(guest), """{"id":"guest"}""") }
    }

    @Test fun aNewAccountLooksExactlyLikeTheGuest() = runBlocking {
        studyAsGuest()
        val collected = topics(guest).collection("food", "A1").words
        // Twice, as after a crash halfway.
        repeat(2) { transfer.adopt(account, guest) }

        assertEquals(setOf("book"), learning(account).savedWordIds())
        assertEquals(listOf("opened"), history.list(account).map { it.id })
        assertEquals(listOf("opened"), history.recentQueries(account))
        assertEquals(collected, topics(account).collection("food", "A1").words)
        assertEquals(5, stats(account).day(studyDay())?.matches)
        assertEquals(5, stats(account).day(studyDay())?.total)
        assertEquals(listOf("session"), feedback.history(account).map { it.sessionId })
        assertEquals(setOf("sense-1"), feedback.encountered(account))
        assertEquals(listOf("food", "home"), interests.read(account).selectedTopicIds)
        assertEquals(CefrLevel.A2, profiles.read(account).level)
        assertEquals(4, survival.int(SurvivalSaves.recordKey(account), 0))
        assertEquals("""{"id":"guest"}""", survival.string(SurvivalSaves.endlessKey(account)))

        assertEquals(0, learning(guest).savedCount())
        assertTrue(history.list(guest).isEmpty())
        assertNull(stats(guest).day(studyDay()))
        assertNull(survival.string(SurvivalSaves.endlessKey(guest)))
    }

    @Test fun anAccountKeepsItsOwnChoicesAndAddsUpTheRest() = runBlocking {
        learning(account).save(word("ticket"), "save")
        history.record(account, word("earlier"))
        stats(account).add(ActivityKind.MATCH, 2)
        feedback.record(account, outcome("own"))
        interests.save(account, InterestDraft(selectedTopicIds = listOf("travel"), completed = true))
        profiles.save(account, LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.B1, updatedAtMillis = 3))
        survival.commit { put(SurvivalSaves.recordKey(account), 9); put(SurvivalSaves.endlessKey(account), """{"id":"own"}""") }
        studyAsGuest()
        transfer.adopt(account, guest)

        assertEquals(setOf("ticket", "book"), learning(account).savedWordIds())
        assertEquals(setOf("earlier", "opened"), history.list(account).map { it.id }.toSet())
        assertEquals(7, stats(account).day(studyDay())?.matches)
        assertEquals(setOf("own", "session"), feedback.history(account).map { it.sessionId }.toSet())
        assertEquals(listOf("travel"), interests.read(account).selectedTopicIds)
        assertEquals(CefrLevel.B1, profiles.read(account).level)
        assertEquals(9, survival.int(SurvivalSaves.recordKey(account), 0))
        assertEquals("""{"id":"own"}""", survival.string(SurvivalSaves.endlessKey(account)))
    }
}
