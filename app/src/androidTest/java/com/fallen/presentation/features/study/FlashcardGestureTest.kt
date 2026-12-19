package com.fallen.presentation.features.study

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.*
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.testDictionary
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val flashcardTestCards = listOf(
    Word("first", 1, "first", meanings = listOf(Meaning("m1", "noun", "one"))),
    Word("second", 1, "second", meanings = listOf(Meaning("m2", "noun", "two"))),
)

@RunWith(AndroidJUnit4::class)
class FlashcardGestureTest {
    @get:Rule val compose = createComposeRule()
    private val history = object : HistoryStore {
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }
    private val pronunciations = CopyOnWriteArrayList<Pair<String, Boolean>>()
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
            pronunciations += word.id to slow
        }
        override fun stop() = Unit
        override fun close() = Unit
    }

    private class StudyFixture(
        private val holdFirstRating: CompletableDeferred<Unit>? = null,
        private val failFirstRating: Boolean = false,
        private val cards: List<Word> = flashcardTestCards,
    ) : LearningStore by DemoLearningStore() {
        val requests = CopyOnWriteArrayList<RatingRequest>()
        val entryCount = AtomicInteger()
        override val isDemo = true
        override suspend fun due() = DuePage(
            cards.map { DueWord(it, "2026-11-07", 1, 1, "cycle", 1) }, "2026-11-07",
        )
        override suspend fun startReview(commandId: String) = StudySession("gesture-session", true, StudySource(), cards)
        override suspend fun ratingContext(sessionId: String, wordId: String) = RatingContext(memoryVersion = 0)
        override suspend fun rate(request: RatingRequest): RatingReceipt {
            requests += request
            val number = entryCount.incrementAndGet()
            if (number == 1 && failFirstRating) error("offline")
            if (number == 1) holdFirstRating?.await()
            val nextWord = cards.getOrNull(cards.indexOfFirst { it.id == request.wordId } + 1)
            return RatingReceipt(nextWord == null, nextWord?.id)
        }
        override suspend fun end(sessionId: String, commandId: String): StudyResult {
            val ratings = requests.distinctBy { it.wordId }
            return StudyResult(sessionId, cards.size, ratings.size,
                ratings.count { it.choice == RatingChoice.REMEMBERED },
                ratings.count { it.choice == RatingChoice.NOT_REMEMBERED }, 0)
        }
    }

    private fun start(fixture: StudyFixture) {
        compose.setContent { FallenTheme { LearningApp(fixture, testDictionary, history, speech, "flashcard-motion-test") } }
        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.onNodeWithText("Bắt đầu ôn", substring = false).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("review_start").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("review_start").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("study_card").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun reveal() {
        compose.onNodeWithTag("flip_card").performClick()
        compose.waitUntil(5_000) { buttonEnabled("rate_remembered") }
    }

    private fun buttonEnabled(tag: String) = runCatching {
        compose.onNodeWithTag(tag).assertIsEnabled()
        true
    }.getOrDefault(false)

    private fun swipeRight() {
        compose.onNodeWithTag("study_card").performTouchInput { swipeRight() }
    }

    @Test fun stackPromotesUpcomingWordsAndShrinksToTheLastCard() {
        val cards = flashcardTestCards + (3..10).map { index ->
            Word("word-$index", 1, "word $index", meanings = listOf(Meaning("m$index", "noun", "meaning $index")))
        }
        val fixture = StudyFixture(cards = cards)
        start(fixture)

        cards.forEachIndexed { index, word ->
            compose.waitUntil(10_000) { compose.onAllNodesWithText(word.spelling).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithTag("study_card").assertCountEquals(1)
            compose.onAllNodesWithTag("study_card_preview").assertCountEquals(minOf(2, cards.lastIndex - index))
            compose.onAllNodesWithTag("study_save").assertCountEquals(0)
            cards.drop(index + 1).forEach { compose.onNodeWithText(it.spelling).assertDoesNotExist() }
            cards.take(index).forEach { compose.onNodeWithText(it.spelling).assertDoesNotExist() }

            reveal()
            if (index % 2 == 0) compose.onNodeWithTag("rate_remembered").performClick()
            else compose.onNodeWithTag("study_card").performTouchInput { swipeLeft() }
        }

        compose.waitUntil(10_000) { compose.onAllNodesWithTag("review_practice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("study_card_stack").assertDoesNotExist()
        assertEquals(cards.map { it.id }, fixture.requests.map { it.wordId })
        compose.onNodeWithText("Dừng", substring = false).performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("results_done").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun reviewShowsContextOnlyAfterReveal() {
        val example = "The journey took three hours."
        val translation = "Chuyến đi mất ba tiếng."
        val word = Word(
            "journey", 1, "journey", image = "asset://figma/418d4.png",
            meanings = listOf(Meaning("m1", "noun", "hành trình", example, translation)),
        )
        val fixture = StudyFixture(cards = listOf(word, flashcardTestCards.last()))
        start(fixture)

        compose.onNodeWithText(example).assertDoesNotExist()
        compose.onNodeWithTag("study_card_image", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("study_swipe_hint", useUnmergedTree = true).assertDoesNotExist()
        reveal()
        compose.onNodeWithText("hành trình").assertIsDisplayed()
        compose.onNodeWithText(example).assertIsDisplayed()
        compose.onNodeWithText(translation).assertIsDisplayed()
        compose.onNodeWithText("← Chưa nhớ · Đã nhớ →").assertDoesNotExist()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("study_card_image", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithTag("rate_remembered").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("second").fetchSemanticsNodes().isNotEmpty() }
        reveal()
        compose.onNodeWithTag("study_swipe_hint", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun pronunciationIconPlaysTheCurrentWordAtEachSpeed() {
        val fixture = StudyFixture()
        start(fixture)

        compose.onNodeWithText("Giữ để nghe chậm").assertDoesNotExist()
        val pronunciation = compose.onNodeWithTag("study_pronunciation")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        pronunciation.performTouchInput { click() }
        pronunciation.performTouchInput { longClick() }

        assertEquals(listOf("first" to false, "first" to true), pronunciations.toList())
        compose.onNodeWithText("Xem nghĩa").assertIsDisplayed()
        assertEquals(0, fixture.entryCount.get())
    }

    @Test fun swipesNeedARevealAndAFullDpThreshold() {
        val fixture = StudyFixture()
        start(fixture)
        val shortDragPx = 48f * compose.density.density

        swipeRight()
        compose.onNodeWithTag("study_card").performTouchInput {
            swipe(start = center, end = Offset(center.x + shortDragPx, center.y), durationMillis = 120)
        }
        assertEquals(0, fixture.entryCount.get())

        reveal()
        compose.onNodeWithTag("study_card").performTouchInput {
            swipe(start = center, end = Offset(center.x + shortDragPx, center.y), durationMillis = 120)
        }
        compose.waitForIdle()
        assertEquals(0, fixture.entryCount.get())

        compose.onNodeWithText("one").assertExists()
        compose.onNodeWithTag("study_card_surface", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("one").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("first").assertExists()
        compose.waitUntil(5_000) { buttonEnabled("rate_remembered") }
        swipeRight()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("second").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, fixture.entryCount.get())
        assertEquals(RatingChoice.REMEMBERED, fixture.requests.single().choice)
    }

    @Test fun swipeLeftRatesNotRememberedAndAdvancesWithoutButtons() {
        val fixture = StudyFixture()
        start(fixture)
        reveal()

        compose.onNodeWithTag("study_card").performTouchInput { swipeLeft() }

        compose.waitUntil(10_000) { compose.onAllNodesWithText("second").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, fixture.entryCount.get())
        assertEquals(RatingChoice.NOT_REMEMBERED, fixture.requests.single().choice)
    }

    @Test fun cardFollowsFingerBeforeReleaseAndCancelledDragReturnsWithoutRating() {
        val fixture = StudyFixture()
        start(fixture)
        reveal()
        val surface = compose.onNodeWithTag("study_card_surface", useUnmergedTree = true)
        val initialLeft = surface.fetchSemanticsNode().boundsInRoot.left

        compose.onNodeWithTag("study_card").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width * 0.04f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(100)
        val draggedLeft = surface.fetchSemanticsNode().boundsInRoot.left
        val ratingsBeforeRelease = fixture.entryCount.get()
        compose.onNodeWithTag("study_swipe_feedback", useUnmergedTree = true).assertExists()

        compose.onNodeWithTag("study_card").performTouchInput { cancel() }
        compose.waitForIdle()
        assertTrue("The card should move right while the finger is still down ($initialLeft to $draggedLeft)", draggedLeft > initialLeft + 20f)
        assertEquals(0, ratingsBeforeRelease)
        assertEquals(initialLeft, surface.fetchSemanticsNode().boundsInRoot.left, 1f)
        assertEquals(0, fixture.entryCount.get())
        compose.onNodeWithTag("study_swipe_feedback", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("rate_remembered").assertIsEnabled()
    }

    @Test fun buttonAndSwipeCannotSubmitTwoRatingsWhileTheStoreIsPending() {
        val release = CompletableDeferred<Unit>()
        val fixture = StudyFixture(holdFirstRating = release)
        start(fixture)
        reveal()

        compose.onNodeWithTag("rate_remembered").performClick()
        compose.waitUntil(10_000) { fixture.entryCount.get() == 1 }
        compose.onNodeWithTag("rate_not_remembered").assertIsNotEnabled()
        runCatching { compose.onNodeWithTag("study_card").performTouchInput { swipeLeft() } }
        assertEquals(1, fixture.entryCount.get())

        release.complete(Unit)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("second").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, fixture.entryCount.get())
    }

    @Test fun failedSwipeRestoresCardAndAllowsRetry() {
        val fixture = StudyFixture(failFirstRating = true)
        start(fixture)
        reveal()
        swipeRight()

        compose.waitUntil(10_000) { fixture.entryCount.get() == 1 && buttonEnabled("rate_remembered") }
        compose.onNodeWithTag("study_card").assertIsDisplayed()
        compose.onAllNodesWithTag("study_card_preview").assertCountEquals(1)
        compose.onNodeWithText("second").assertDoesNotExist()
        compose.onNodeWithTag("rate_remembered").performClick()
        compose.waitUntil(10_000) { fixture.entryCount.get() == 2 }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("second").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("study_card_preview").assertCountEquals(0)
        assertEquals(2, fixture.entryCount.get())
    }
}
