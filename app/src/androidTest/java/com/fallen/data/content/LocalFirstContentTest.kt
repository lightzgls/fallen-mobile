package com.fallen.data.content

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.core.errors.LearningException
import com.fallen.data.UnreachableBackend
import com.fallen.data.local.dictionary.AssetDictionaryBundle
import com.fallen.data.local.dictionary.OfflineKala
import com.fallen.data.local.dictionary.PublishedDictionaryDatabase
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.FirebaseRecommendationRepository
import com.fallen.data.store.GuestLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.StudySource
import com.fallen.presentation.features.dictionary.DictionaryLookup
import com.fallen.app.di.LearningGraph
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.UUID

/**
 * What a learner can do while the phone has Wi-Fi but the backend is down. Every case runs for a
 * guest and an account, against a backend that fails at once and one that never answers.
 */
@RunWith(Parameterized::class)
class LocalFirstContentTest(private val signedIn: Boolean, private val hangs: Boolean) {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val owner = (if (signedIn) "account-" else "guest-") + UUID.randomUUID()
    private val backend = UnreachableBackend(hangs)
    private val local = SQLiteLocalLearningStore(context, owner)

    @After fun removeOwner() = runBlocking { LocalLearningDatabase(context).removeOwner(owner) }

    @Ignore("Fails until LOCAL-03")
    @Test fun topicsOpen() {
        val topics = answers("topics") { topicStore().topics(emptyList(), signedIn) }
        assertEquals(14, topics.size)
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-03")
    @Test fun topicLessonHasWords() {
        val lesson = answers("lesson") { topicStore().lesson("travel", "A2", listOf("travel"), signedIn) }
        assertEquals(10, lesson.words.size)
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-03")
    @Test fun recommendedSessionHasWords() {
        val repository = FirebaseRecommendationRepository(backend, offlineTopics = { OfflineKala.open(context)?.topics().orEmpty() })
        val session = answers("recommendation") {
            repository.fetchSession(owner, LearnerProfile(listOf("travel"), CefrLevel.A2), AdaptiveFeedbackSnapshot())
        }
        assertTrue(session.items.isNotEmpty())
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-02")
    @Test fun misspeltWordSuggestsCorrections() {
        val found = answers("typo") { lookup().search("recieve", quick = false) }
        assertTrue(found.items.map { it.spelling }.toString(), found.items.any { it.spelling == "receive" })
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-02")
    @Test fun unknownWordIsEmptyNotAnError() {
        val found = answers("unknown") { lookup().search("zzqxv", quick = false) }
        assertTrue(found.items.isEmpty())
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-02")
    @Test fun vietnameseLookupFindsEnglishWords() {
        val found = answers("vietnamese") { lookup().search("hạnh phúc", quick = false) }
        assertTrue(found.items.map { it.spelling }.toString(), found.items.any { it.spelling == "happy" })
        noBackendCalls()
    }

    @Ignore("Fails until LOCAL-03")
    @Test fun studyingADeckNeedsNoBackend() {
        // An account studies decks on the backend; a guest caches the words but first needs the catalogue.
        val remote = FirebaseLearningStore(backend, null)
        val store = if (signedIn) remote else GuestLearningStore(context, remote, local)
        answers("decks") { store.decks() }
        answers("saved words session") { store.start(StudySource(null, null), "CONTINUE", null, UUID.randomUUID().toString()) }
        noBackendCalls()
    }

    private fun topicStore() = TopicStore(context, backend, owner, local)

    private fun lookup() = DictionaryLookup(
        FirebaseLearningStore(backend, null), dictionary, local, LearningGraph.get(context).history, owner,
    )

    /** Runs [action] as a screen would: anything slower than [PATIENCE_MILLIS] counts as broken. */
    private fun <T : Any> answers(label: String, action: suspend () -> T): T {
        val started = System.nanoTime()
        val result = runBlocking {
            withTimeoutOrNull(PATIENCE_MILLIS) {
                try {
                    Result.success(action())
                } catch (error: LearningException) {
                    Result.failure(error)
                }
            }
        }
        Log.i("LocalFirst", "$label account=$signedIn hangs=$hangs ${(System.nanoTime() - started) / 1_000_000} ms ok=${result?.isSuccess} calls=${backend.calls}")
        return checkNotNull(result) { "$label: still waiting for ${backend.calls} after $PATIENCE_MILLIS ms" }.getOrThrow()
    }

    private fun noBackendCalls() = assertEquals(emptyList<String>(), backend.calls.toList())

    companion object {
        private const val PATIENCE_MILLIS = 3_000L
        private val dictionary by lazy {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            PublishedDictionaryDatabase(context, includeSample = true, bundle = AssetDictionaryBundle(context)).also {
                runBlocking { it.hasCompleteRelease() } // Copies the bundle in on a fresh install; not part of any timing.
            }
        }

        @JvmStatic
        @Parameterized.Parameters(name = "account={0},hangs={1}")
        fun cases() = listOf(false, true).flatMap { signedIn -> listOf(false, true).map { arrayOf<Any>(signedIn, it) } }
    }
}
