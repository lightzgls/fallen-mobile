package com.fallen.data.sync

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.testing.TestTopicSenses
import com.fallen.core.errors.LearningException
import com.fallen.data.game.SurvivalSaves
import com.fallen.data.preferences.LocalAdaptiveFeedbackStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.preferences.OnboardingDraftStore
import com.fallen.data.preferences.PreferencesFile
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.database.AppDatabase
import com.fallen.data.learner.RoomHistoryStore
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.data.stats.LocalStatsRepository
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.Word
import com.fallen.domain.model.studyDay
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Two devices of one learner, kept apart as two owners on this one, with the backend's storage in between. */
class LearnerDataSyncTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val backend = RowStorage()
    private val devices = mutableListOf<Device>()
    private var time = 1_000L

    @After fun clean() = runBlocking { devices.forEach { it.remove() } }

    private inner class Device(name: String) {
        val owner = "$name-${UUID.randomUUID()}"
        private val database = AppDatabase.build(context, null)
        private val learningDatabase = LocalLearningDatabase(context)
        private val senses = TestTopicSenses((1..30).map { "sense-$it" })
        val learning = SQLiteLocalLearningStore(context, owner)
        val history = RoomHistoryStore(database)
        val topics = TopicStore(owner, learning, senses)
        val stats = LocalStatsRepository(learningDatabase, owner, ::studyDay)
        val profiles = LocalLearnerProfileStore(context)
        val interests = OnboardingDraftStore(context)
        val feedback = LocalAdaptiveFeedbackStore(context)
        val survival = PreferencesFile.get(context, SurvivalSaves.FILE)
        val sync = LearnerDataSync(
            backend, database.sync(),
            listOf(LearningRecords(learningDatabase, senses), HistoryRecords(history), PreferenceRecords(context)),
            signedIn = { true },
            now = { ++time },
        )

        init { devices += this }

        suspend fun sync() = sync.sync(owner)

        suspend fun remove() {
            learningDatabase.removeOwner(owner)
            profiles.clear(owner)
            interests.clear(owner)
            feedback.clear(owner)
            SurvivalSaves(context).clear(owner)
            database.close()
        }

        suspend fun rate(session: StudySession, word: Word, choice: RatingChoice) =
            learning.rate(RatingRequest(session.id, word.id, choice, UUID.randomUUID().toString(), learning.ratingContext(session.id, word.id)))
    }

    /** What syncLearnerData does, without Firestore. */
    private class RowStorage : LearningCallable {
        var available = true
        var loseNextReply = false
        var calls = 0
        private val rows = linkedMapOf<Pair<Any?, Any?>, Pair<Long, Map<String, Any?>>>()
        private var head = 0L

        fun reset() {
            rows.clear()
            head = 0
        }

        override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> {
            calls++
            if (!available) throw LearningException("UNAVAILABLE")
            check(name == "syncLearnerData") { "Unexpected call to $name" }
            val asked = payload["cursor"] as Long
            val cursor = if (asked > head) 0 else asked
            if (cursor < head || cursor != asked) {
                val page = rows.values.filter { it.first > cursor }.sortedBy { it.first }.take(PAGE)
                return mapOf(
                    "saved" to false,
                    "cursor" to if (page.size < PAGE) head else page.last().first,
                    "items" to page.map { it.second },
                )
            }
            val changes = (payload["changes"] as List<*>).map { it.asMap() }
            check(changes.size <= PAGE)
            changes.forEach { rows[it["collection"] to it["key"]] = ++head to it }
            if (loseNextReply) {
                loseNextReply = false
                throw LearningException("UNAVAILABLE")
            }
            return mapOf("saved" to true, "cursor" to head, "items" to emptyList<Any>())
        }

        private companion object { const val PAGE = 100 }
    }

    private fun word(id: String) = Word(id, 1, id, meanings = listOf(Meaning("m-$id", "noun", "nghĩa $id")))

    @Test fun aNewDeviceGetsEverythingTheFirstOneHas() = runBlocking {
        val phone = Device("phone")
        (1..130).forEach { phone.learning.save(word("w$it"), "save-$it") }
        phone.learning.remove(checkNotNull(phone.learning.savedWord("w130")), "remove")
        val lesson = phone.topics.lesson("food", "A1")
        val session = phone.learning.startTopic("food", lesson.releaseId, lesson.words)
        phone.rate(session, lesson.words[0], RatingChoice.REMEMBERED)
        phone.rate(session, lesson.words[1], RatingChoice.NOT_REMEMBERED)
        phone.stats.add(ActivityKind.MATCH, 5)
        phone.history.record(phone.owner, word("looked-up"))
        phone.history.recordQuery(phone.owner, "looked")
        val profile = LearnerProfile(selectedTopicIds = listOf("food"), level = CefrLevel.A2, updatedAtMillis = 5)
        phone.profiles.save(phone.owner, profile)
        phone.interests.save(phone.owner, InterestDraft(selectedTopicIds = listOf("food"), completed = true))
        phone.feedback.recordEncountered(phone.owner, listOf("sense-9"))
        phone.survival.commit { put(SurvivalSaves.recordKey(phone.owner), 7); put(SurvivalSaves.journeyKey(phone.owner), """{"id":"run"}""") }
        phone.sync()

        val tablet = Device("tablet")
        tablet.sync()
        assertEquals(phone.learning.savedWordIds(), tablet.learning.savedWordIds())
        assertEquals(130, tablet.learning.savedCount()) // 129 saved by hand and the one not remembered
        assertEquals(word("w1"), tablet.learning.savedWord("w1")?.word)
        assertEquals(1, tablet.learning.savedWord("w1")?.reviewLevel)
        assertEquals(lesson.words.map { it.id }, tablet.topics.collection("food", "A1").words.map { it.id })
        assertEquals(setOf("sense-1"), tablet.topics.collection("food", "A1").learnedMeaningIds)
        assertEquals(phone.stats.overview(), tablet.stats.overview())
        assertEquals(phone.stats.day(studyDay()), tablet.stats.day(studyDay()))
        assertEquals(listOf("looked-up"), tablet.history.list(tablet.owner).map { it.id })
        assertEquals(listOf("looked"), tablet.history.recentQueries(tablet.owner))
        assertEquals(profile, tablet.profiles.read(tablet.owner))
        assertEquals(listOf("food"), tablet.interests.read(tablet.owner).selectedTopicIds)
        assertEquals(setOf("sense-9"), tablet.feedback.encountered(tablet.owner))
        assertEquals(7, tablet.survival.int(SurvivalSaves.recordKey(tablet.owner), 0))
        assertEquals("""{"id":"run"}""", tablet.survival.string(SurvivalSaves.journeyKey(tablet.owner)))

        // Nothing is left to send on either side.
        val calls = backend.calls
        tablet.sync.sync(tablet.owner, pull = false)
        phone.sync.sync(phone.owner, pull = false)
        assertEquals(calls, backend.calls)
    }

    @Test fun answersOfflineOnTwoDevicesAddUp() = runBlocking {
        val phone = Device("phone")
        phone.learning.save(word("book"), "save")
        phone.sync()
        val tablet = Device("tablet")
        tablet.sync()

        backend.available = false
        phone.stats.add(ActivityKind.MATCH, 3)
        tablet.stats.add(ActivityKind.LISTEN, 4)
        phone.learning.save(word("ticket"), "save-ticket")
        tablet.learning.remove(checkNotNull(tablet.learning.savedWord("book")), "remove-book")
        listOf(phone, tablet).forEach { device ->
            try {
                device.sync()
                fail("The backend was off")
            } catch (error: LearningException) {
                assertEquals("UNAVAILABLE", error.code)
            }
        }
        backend.available = true
        repeat(2) { listOf(phone, tablet).forEach { it.sync() } }

        for (device in listOf(phone, tablet)) {
            assertEquals(setOf("ticket"), device.learning.savedWordIds())
            val day = checkNotNull(device.stats.day(studyDay()))
            assertEquals(listOf(7, 3, 4), listOf(day.total, day.matches, day.listens))
        }
    }

    @Test fun theLaterChangeToOneRecordWins() = runBlocking {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.sync()
        tablet.sync()
        fun choose(device: Device, level: CefrLevel) = device.profiles.save(device.owner, LearnerProfile(level = level, updatedAtMillis = 1))
        backend.available = false
        choose(tablet, CefrLevel.A1)
        runCatching { tablet.sync() }
        choose(phone, CefrLevel.B1)
        runCatching { phone.sync() }
        backend.available = true
        phone.sync()
        tablet.sync()
        phone.sync()
        assertEquals(CefrLevel.B1, phone.profiles.read(phone.owner).level)
        assertEquals(CefrLevel.B1, tablet.profiles.read(tablet.owner).level)
    }

    @Test fun aLostReplyDoesNotCountAnythingTwice() = runBlocking {
        val phone = Device("phone")
        phone.stats.add(ActivityKind.MATCH, 5)
        backend.loseNextReply = true
        runCatching { phone.sync() }
        phone.stats.add(ActivityKind.MATCH, 1)
        phone.sync()
        val tablet = Device("tablet")
        tablet.sync()
        assertEquals(6, tablet.stats.day(studyDay())?.total)
        assertEquals(6, phone.stats.day(studyDay())?.total)
    }

    @Test fun aClearedHistoryStaysClearedElsewhere() = runBlocking {
        val phone = Device("phone")
        phone.history.record(phone.owner, word("book"))
        phone.sync()
        val tablet = Device("tablet")
        tablet.sync()
        tablet.history.clear(tablet.owner)
        tablet.sync()
        phone.sync()
        assertTrue(phone.history.list(phone.owner).isEmpty())
    }

    @Test fun aResetBackendGetsTheRecordsBack() = runBlocking {
        val phone = Device("phone")
        (1..5).forEach { phone.learning.save(word("w$it"), "save-$it") }
        phone.sync()
        backend.reset()
        phone.sync()
        val tablet = Device("tablet")
        tablet.sync()
        assertEquals(5, tablet.learning.savedCount())
        assertEquals(5, phone.learning.savedCount())
    }

    @Test fun joiningAnAccountKeepsItsChoicesAndAddsTheWords() = runBlocking {
        val phone = Device("phone")
        phone.learning.save(word("book"), "save")
        phone.profiles.save(phone.owner, LearnerProfile(level = CefrLevel.B1, updatedAtMillis = 5))
        phone.interests.save(phone.owner, InterestDraft(selectedTopicIds = listOf("travel"), completed = true))
        phone.sync()

        val borrowed = Device("borrowed")
        borrowed.learning.save(word("ticket"), "save")
        borrowed.profiles.save(borrowed.owner, LearnerProfile(level = CefrLevel.A1, updatedAtMillis = 0))
        borrowed.interests.save(borrowed.owner, InterestDraft(selectedTopicIds = listOf("food"), completed = true))
        borrowed.sync()
        assertEquals(setOf("book", "ticket"), borrowed.learning.savedWordIds())
        assertEquals(CefrLevel.B1, borrowed.profiles.read(borrowed.owner).level)
        assertEquals(listOf("travel"), borrowed.interests.read(borrowed.owner).selectedTopicIds)
        phone.sync()
        assertEquals(setOf("book", "ticket"), phone.learning.savedWordIds())
    }

    @Test fun nothingIsSentForAnotherLearner() = runBlocking {
        val device = Device("phone")
        val database = AppDatabase.build(context, null)
        LearnerDataSync(backend, database.sync(), listOf(HistoryRecords(device.history)), signedIn = { false }).sync(device.owner)
        assertEquals(0, backend.calls)
        assertNull(database.sync().cursor(device.owner))
        assertFalse(database.sync().rows(device.owner).any())
        database.close()
    }
}
