package com.fallen.data.sync

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.core.errors.LearningException
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.preferences.OnboardingDraftStore
import com.fallen.data.remote.PublicImages
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.stats.LocalStatsRepository
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Word
import com.fallen.domain.model.studyDay
import com.fallen.testing.TestTopicSenses
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** An account from before the app kept its records on the device. */
class AccountImportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val owner = "older-${UUID.randomUUID()}"
    private val learning = SQLiteLocalLearningStore(context, owner)
    private val database = LocalLearningDatabase(context)
    private val profiles = LocalLearnerProfileStore(context)
    private val interests = OnboardingDraftStore(context)
    private val senses = TestTopicSenses(listOf("coffee", "tea"))
    private val today = studyDay().toString()
    private val calls = mutableListOf<String>()
    private val backend = LearningCallable { name, payload ->
        calls += name
        when (name) {
            "syncVocabulary" -> mapOf("items" to listOf(
                saved("book", active = true, level = 3), saved("removed-here", active = true, level = 1), saved("removed-there", active = false, level = 1),
            ))
            "getTopicCollection" -> {
                assertEquals("food", payload["topicId"])
                if (payload["after"] == null) page("coffee", next = 1) else page("tea", next = null)
            }
            "getLearningDays" -> mapOf("items" to listOf(
                mapOf("dayKey" to today, "totalCount" to 9, "matchCount" to 4, "srsCount" to 2, "listenCount" to 0),
                mapOf("dayKey" to "2026-12-01", "totalCount" to 3, "matchCount" to 0, "srsCount" to 0, "listenCount" to 0),
            ))
            else -> error("Unexpected call to $name")
        }
    }
    private val import = AccountImport(
        backend, PublicImages(backend, null), { learning }, senses,
        { AccountProfile("Learner", 1, "INITIALS", null, null, englishLevel = "B1") }, profiles, interests,
    )

    @After fun clean() = runBlocking {
        database.removeOwner(owner)
        profiles.clear(owner)
        interests.clear(owner)
    }

    private fun saved(id: String, active: Boolean, level: Int) = mapOf(
        "wordId" to id, "membershipVersion" to 1, "active" to active,
        "word" to mapOf("wordId" to id, "wordVersion" to 1, "spelling" to id),
        "plan" to mapOf("level" to level, "dueDate" to "2026-12-25", "version" to 4, "cycleId" to "cycle"),
    )

    private fun page(id: String, next: Int?) = mapOf(
        "items" to listOf(mapOf("wordId" to id, "meaningId" to id, "spelling" to id, "wordVersion" to 1, "releaseId" to "old", "meaning" to mapOf("id" to id, "text" to id))),
        "learnedMeaningIds" to listOf("coffee"),
        "studiedMeanings" to listOf(mapOf("meaningId" to "coffee", "learnedAt" to "2026-12-01T00:00:00Z")),
        "reviewEvidence" to listOf(mapOf("meaningId" to "coffee", "cefr" to "A1", "day" to "2026-12-02", "remembered" to true)),
        "nextPosition" to next,
    )

    @Test fun itsWordsTopicsAndDaysArriveOnce() = runBlocking {
        learning.save(Word("removed-here", 1, "removed-here"), "save")
        learning.remove(checkNotNull(learning.savedWord("removed-here")), "remove")
        val stats = LocalStatsRepository(database, owner, ::studyDay)
        stats.add(ActivityKind.MATCH, 3)
        profiles.save(owner, LearnerProfile(level = CefrLevel.A1, updatedAtMillis = 0)) // taken over from a guest

        assertTrue(import.run(owner))
        assertEquals(setOf("book"), learning.savedWordIds())
        assertEquals(3, learning.savedWord("book")?.reviewLevel)
        val topic = TopicStore(owner, learning, senses).collection("food", "A1")
        assertEquals(listOf("coffee", "tea"), topic.words.map { it.id })
        assertEquals(setOf("coffee"), topic.learnedMeaningIds)
        assertEquals(setOf("coffee"), learning.learnedTopicMeaningIds())
        val day = checkNotNull(stats.day(studyDay()))
        assertEquals("Answers given here were already counted there", listOf(9, 4, 2), listOf(day.total, day.matches, day.reviews))
        assertEquals(CefrLevel.B1, profiles.read(owner).level)

        calls.clear()
        assertFalse(import.run(owner))
        assertTrue(calls.isEmpty())
    }

    @Test fun aTopicTheBackendDoesNotKnowIsLeftOut() = runBlocking {
        val older = LearningCallable { name, payload ->
            if (name == "getTopicCollection") throw LearningException("VALIDATION_FAILED") else backend.call(name, payload)
        }
        val import = AccountImport(
            older, PublicImages(older, null), { learning }, senses,
            { AccountProfile("Learner", 1, "INITIALS", null, null) }, profiles, interests,
        )
        assertTrue(import.run(owner))
        assertEquals(setOf("book", "removed-here"), learning.savedWordIds())
        assertTrue(learning.learnedTopicMeaningIds().isEmpty())
    }
}
