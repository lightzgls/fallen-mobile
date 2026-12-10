package com.fallen.app

import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.data.store.topicMeaningId
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RollingTopicSessionTest {
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun refillsAtSevenAndSeventeenWhilePreservingTheActiveCard() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "rolling-food-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        fun id(number: Int) = "food-" + number.toString().padStart(2, '0')
        val items = (1..30).map { number ->
            val word = id(number)
            mapOf(
                "wordId" to word, "meaningId" to word, "wordVersion" to 1, "spelling" to word,
                "meaning" to mapOf("id" to word, "text" to word),
                "scores" to mapOf("food" to (1.0 - number / 100.0)),
            )
        }
        var networkUp = true
        val store = TopicStore(context, LearningCallable { name, _ ->
            if (!networkUp) throw LearningException("UNAVAILABLE")
            assertEquals("getOfflineTopicPack", name)
            mapOf("releaseId" to "pilot", "items" to items)
        }, owner, local)
        val first = store.collection("food", "A1", emptyList(), signedIn = false)
        assertEquals((1..10).map(::id), first.words.map(Word::topicMeaningId))
        networkUp = false

        val model = withContext(Dispatchers.Main) {
            LearningViewModel(DemoLearningStore(), LearningGraph.get(context).history, speech, owner,
                initialQuery = null, quick = false, localLearningStore = local)
        }
        val firstRefillStarted = CompletableDeferred<Unit>()
        val letFirstRefillFinish = CompletableDeferred<Unit>()
        val requests = mutableListOf<Int>()
        val streaks = mutableListOf<Int>()

        suspend fun await(predicate: (LearningUiState) -> Boolean) =
            withTimeout(5_000) { model.state.first(predicate) }

        suspend fun rate(number: Int) {
            withContext(Dispatchers.Main) {
                if (!model.state.value.revealedOnce) model.flip()
                model.rate(RatingChoice.REMEMBERED)
            }
            await { it.studyIndex == number && !it.busy }
        }

        withContext(Dispatchers.Main) {
            model.navigate(LearningPage.TOPIC)
            model.startTopic("food", first.releaseId, first.words) { seen, streak ->
                requests += seen.size
                streaks += streak
                if (seen.size == 10) {
                    firstRefillStarted.complete(Unit)
                    letFirstRefillFinish.await()
                }
                store.lesson("food", "A1", emptyList(), signedIn = false, seen).words
            }
        }
        await { it.page == LearningPage.STUDY && !it.busy }
        for (number in 1..6) rate(number)
        assertFalse(firstRefillStarted.isCompleted)
        rate(7)
        withTimeout(5_000) { firstRefillStarted.await() }

        rate(8)
        withContext(Dispatchers.Main) { model.flip() }
        letFirstRefillFinish.complete(Unit)
        val firstExtension = await { it.session?.words?.size == 20 && !it.loadingTopicWords }
        assertEquals(8, firstExtension.studyIndex)
        assertTrue(firstExtension.flipped)
        assertEquals(id(9), firstExtension.session!!.words[firstExtension.studyIndex].topicMeaningId)
        assertEquals((1..20).map(::id), store.cachedOfflineCollection("food")!!.words.map(Word::topicMeaningId))

        for (number in 9..16) rate(number)
        assertEquals(20, model.state.value.session?.words?.size)
        rate(17)
        val secondExtension = await { it.session?.words?.size == 30 && !it.loadingTopicWords }
        assertEquals(17, secondExtension.studyIndex)
        assertEquals((1..30).map(::id), secondExtension.session!!.words.map(Word::topicMeaningId))
        assertEquals((1..30).map(::id), store.cachedOfflineCollection("food")!!.words.map(Word::topicMeaningId))
        assertEquals(listOf(10, 20), requests)
        assertEquals(listOf(7, 17), streaks)
    }

    @Test fun fourCardTopicRetriesAtTheEndWhenTheEarlyRefillHasNoWords() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "short-topic-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        fun words(numbers: IntRange) = numbers.map { n ->
            Word("word-$n", 1, "word-$n", meanings = listOf(Meaning("meaning-$n", "noun", "meaning-$n")))
        }
        var calls = 0
        val model = withContext(Dispatchers.Main) {
            LearningViewModel(DemoLearningStore(), LearningGraph.get(context).history, speech, owner,
                initialQuery = null, quick = false, localLearningStore = local)
        }
        withContext(Dispatchers.Main) {
            model.navigate(LearningPage.TOPIC)
            model.startTopic("camping", "pilot", words(1..4)) { seen, streak ->
                assertEquals((1..4).map { "meaning-$it" }.toSet(), seen)
                assertEquals(if (calls == 0) 1 else 0, streak)
                calls++
                if (calls == 1) emptyList() else words(5..14)
            }
        }
        suspend fun await(predicate: (LearningUiState) -> Boolean) =
            withTimeout(5_000) { model.state.first(predicate) }
        await { it.page == LearningPage.STUDY && !it.busy }
        for (number in 1..4) {
            withContext(Dispatchers.Main) {
                model.flip()
                model.rate(RatingChoice.REMEMBERED)
            }
            await { it.studyIndex == number && !it.busy && !it.loadingTopicWords }
            if (number < 4) assertEquals(1, calls)
        }
        val expanded = await { it.session?.words?.size == 14 && !it.loadingTopicWords }
        assertEquals(4, expanded.studyIndex)
        assertEquals("meaning-5", expanded.session!!.words[4].topicMeaningId)
        assertEquals(2, calls)
    }

    @Test fun missedRatingResetsFastLearnerTrialStreakForTheNextRefill() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "streak-topic-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        fun words(numbers: IntRange) = numbers.map { n ->
            Word("word-$n", 1, "word-$n", meanings = listOf(Meaning("meaning-$n", "noun", "meaning-$n")))
        }
        val requests = mutableListOf<Int>()
        val model = withContext(Dispatchers.Main) {
            LearningViewModel(DemoLearningStore(), LearningGraph.get(context).history, speech, owner,
                initialQuery = null, quick = false, localLearningStore = local)
        }
        withContext(Dispatchers.Main) {
            model.navigate(LearningPage.TOPIC)
            model.startTopic("camping", "pilot", words(1..10)) { _, streak ->
                requests += streak
                if (requests.size == 1) words(11..12) else emptyList()
            }
        }
        suspend fun await(predicate: (LearningUiState) -> Boolean) =
            withTimeout(5_000) { model.state.first(predicate) }
        suspend fun rate(number: Int, choice: RatingChoice) {
            withContext(Dispatchers.Main) {
                if (!model.state.value.revealedOnce) model.flip()
                model.rate(choice)
            }
            await { it.studyIndex == number && !it.busy }
        }

        await { it.page == LearningPage.STUDY && !it.busy }
        for (number in 1..7) rate(number, RatingChoice.REMEMBERED)
        await { it.session?.words?.size == 12 && !it.loadingTopicWords }
        assertEquals(listOf(7), requests)

        rate(8, RatingChoice.NOT_REMEMBERED)
        rate(9, RatingChoice.REMEMBERED)
        await { !it.loadingTopicWords }
        assertEquals(listOf(7, 1), requests)
    }

    @Test fun lateRefillDoesNotChangeAnEndedSession() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "closed-topic-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        val words = (1..5).map { n ->
            Word("word-$n", 1, "word-$n", meanings = listOf(Meaning("meaning-$n", "noun", "meaning-$n")))
        }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val returned = CompletableDeferred<Unit>()
        val model = withContext(Dispatchers.Main) {
            LearningViewModel(DemoLearningStore(), LearningGraph.get(context).history, speech, owner,
                initialQuery = null, quick = false, localLearningStore = local)
        }
        withContext(Dispatchers.Main) {
            model.navigate(LearningPage.TOPIC)
            model.startTopic("camping", "pilot", words.take(4)) { _, _ ->
                withContext(NonCancellable) {
                    started.complete(Unit)
                    withTimeout(5_000) { release.await() }
                    returned.complete(Unit)
                    words.takeLast(1)
                }
            }
        }
        try {
            withTimeout(5_000) { model.state.first { it.page == LearningPage.STUDY && !it.busy } }
            withContext(Dispatchers.Main) {
                model.flip()
                model.rate(RatingChoice.REMEMBERED)
            }
            withTimeout(5_000) {
                started.await()
                model.state.first { !it.busy && it.loadingTopicWords }
            }
            withContext(Dispatchers.Main) { model.endSession() }
            withTimeout(5_000) { model.state.first { it.page == LearningPage.RESULT && !it.busy } }

            release.complete(Unit)
            withTimeout(5_000) { returned.await() }
            withContext(Dispatchers.Main) {
                val state = model.state.value
                assertEquals(LearningPage.RESULT, state.page)
                assertEquals(words.take(4).map(Word::id), state.session?.words?.map(Word::id))
                assertEquals(null, state.topicWordsError)
                assertFalse(state.loadingTopicWords)
            }
        } finally {
            release.complete(Unit)
        }
    }
}
