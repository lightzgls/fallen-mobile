package com.fallen.data.game

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.learner.DeviceLearningStore
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.remote.FirebaseDeckDownloads
import com.fallen.data.remote.PublicImages
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameSourceKind
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Games for a learner whose backend is down. */
class LocalGameRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph = LearningGraph.get(context)
    private val owner = "games-" + UUID.randomUUID()
    private val backend = UnreachableBackend()
    private val local = SQLiteLocalLearningStore(context, owner)
    private val profiles = LocalLearnerProfileStore(context)
    private val games = LocalGameRepository(
        owner, DeviceLearningStore(context, FirebaseDeckDownloads(backend, PublicImages(backend, null)), local),
        TopicStore(owner, local, graph.topicContent), profiles, graph.stats(owner),
    )

    @After fun removeOwner() = runBlocking {
        profiles.clear(owner)
        LocalLearningDatabase(context).removeOwner(owner)
    }

    @Test fun everyTopicCanBePlayedBeforeAnythingIsSaved() = runBlocking {
        profiles.save(owner, LearnerProfile(listOf("travel", "food"), CefrLevel.A2))
        for (mode in GameMode.entries) {
            val sources = games.sources(mode)
            assertEquals(GameSourceKind.SAVED, sources.first().kind)
            assertFalse(sources.first().isReady(mode))
            val topics = sources.filter { it.kind == GameSourceKind.TOPIC }
            assertEquals(14, topics.size)
            assertEquals(listOf("travel", "food"), topics.take(2).map { it.id })
            assertTrue(topics.all { it.level == "A2" && it.isReady(mode) })
            for (topic in topics) {
                val game = games.start(mode, topic)
                assertEquals("${topic.id} $mode", mode.minimumWords, game.round.questions.size)
            }
        }
        assertEquals(emptyList<String>(), backend.calls.toList())
    }

    @Test fun savedWordsUnfitForAGameAreNotCounted() = runBlocking {
        save("ticket", "vé")
        save("check in", "làm thủ tục")
        save("ATM", "máy rút tiền")
        save("internationalization", "quốc tế hoá")
        save("pass", "vé")
        assertEquals(2, games.sources(GameMode.LISTEN_AND_TYPE).first().words)
        // "ticket" and "pass" share a meaning, so only one of them can be in a round.
        assertEquals(4, games.sources(GameMode.MATCH_MEANINGS).first().words)
        try {
            games.start(GameMode.MATCH_MEANINGS, games.sources(GameMode.MATCH_MEANINGS).first())
            fail("Four pairs are not a round")
        } catch (expected: LearningException) {
            assertEquals("INSUFFICIENT_GAME_SOURCE", expected.code)
        }
    }

    @Test fun scoresFirstAnswersAndCountsHintsAndSkipsApart() = runBlocking {
        repeat(5) { save("word" + "abcde"[it], "nghĩa $it") }
        val game = games.start(GameMode.MATCH_MEANINGS, games.sources(GameMode.MATCH_MEANINGS).first())
        val ids = game.round.questions.map { it.id }
        val saved = games.save(
            game,
            listOf(
                GameAnswer(ids[0], correct = true), GameAnswer(ids[1], correct = true),
                GameAnswer(ids[2], correct = false), GameAnswer(ids[2], correct = true),
                GameAnswer(ids[3], correct = true, hinted = true),
            ),
        )
        try {
            games.next(saved)
            fail("Five words make one round")
        } catch (expected: LearningException) {
            assertEquals("SOURCE_EXHAUSTED", expected.code)
        }
        val result = games.end(saved)
        assertEquals(listOf(2, 2, 1, 2), listOf(result.correct, result.incorrect, result.unanswered, result.bestStreak))
        assertEquals(50, result.accuracy)
        assertEquals(4, result.practiced)
    }

    private suspend fun save(spelling: String, meaning: String) {
        val id = spelling.replace(' ', '-')
        local.save(Word(id, 1, spelling, meanings = listOf(Meaning("m-$id", "noun", meaning))), "save-$id")
    }
}
