package com.fallen.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.domain.store.LearningStore
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalLearningJourneyTest {
    @get:Rule val compose = createComposeRule()

    private val entry = LocalDictionaryEntry(
        DictionaryDirection.ENGLISH_VIETNAMESE, "sprint", "/sprɪnt/", "chạy nước rút",
        "<section><div class=\"m\">chạy nước rút</div></section>", "chạy nước rút",
    )
    private val dictionary = object : LocalDictionaryReader {
        override suspend fun search(query: String, limit: Int) = if (query == "sprint") listOf(entry) else emptyList()
        override suspend fun entry(direction: DictionaryDirection, headword: String) = entry.takeIf { it.direction == direction && it.headword == headword }
    }
    private val history = object : HistoryStore {
        val words = linkedMapOf<String, Word>()
        override suspend fun list(owner: String) = words.values.toList()
        override suspend fun record(owner: String, word: Word) { words[word.id] = word }
        override suspend fun clear(owner: String) { words.clear() }
    }
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }
    private val cloudDelegate = DemoLearningStore()
    private val cloudSearches = AtomicInteger()
    private val cloud = object : LearningStore by cloudDelegate {
        override val isDemo = false
        override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage {
            cloudSearches.incrementAndGet()
            return cloudDelegate.search(query, cursor, releaseId)
        }
        override suspend fun quickLookup(query: String): WordPage = search(query)
        override suspend fun word(id: String, releaseId: String?): Word {
            rejectLocal(id)
            return cloudDelegate.word(id, releaseId)
        }
        override suspend fun connections(word: Word, type: ConnectionType): List<Connection> {
            rejectLocal(word.id)
            return cloudDelegate.connections(word, type)
        }
        override suspend fun save(word: Word, commandId: String, origin: String, studyId: String?): SavedWord {
            rejectLocal(word.id)
            studyId?.let(::rejectLocal)
            return cloudDelegate.save(word, commandId, origin, studyId)
        }
        override suspend fun ratingContext(sessionId: String, wordId: String): RatingContext {
            rejectLocal(sessionId); rejectLocal(wordId)
            return cloudDelegate.ratingContext(sessionId, wordId)
        }
        override suspend fun rate(request: RatingRequest): RatingReceipt {
            rejectLocal(request.sessionId); rejectLocal(request.wordId)
            return cloudDelegate.rate(request)
        }
        override suspend fun end(sessionId: String, commandId: String): StudyResult {
            rejectLocal(sessionId)
            return cloudDelegate.end(sessionId, commandId)
        }
    }

    private fun rejectLocal(id: String) {
        check(!id.startsWith("local:") && !id.startsWith("local-session:")) { "Device ID reached account store: $id" }
    }
    private fun awaitTag(tag: String) = compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun awaitEnabled(tag: String) = compose.waitUntil(15_000) {
        try { compose.onNodeWithTag(tag).assertIsEnabled(); true } catch (_: AssertionError) { false }
    }

    @Test fun saveHistoryVocabularyFlashcardAndResultStayOnDevice() {
        val owner = "local-ui-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, owner)
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, localDictionary = dictionary, localLearningStore = local) } }

        compose.onNodeWithTag("search_input").performTextInput("sprint")
        awaitTag("local_ENGLISH_VIETNAMESE:sprint")
        assertEquals(0, cloudSearches.get())
        compose.onNodeWithTag("local_ENGLISH_VIETNAMESE:sprint").performClick()
        awaitTag("save_local_word")
        compose.onNodeWithTag("save_local_word").performClick()
        compose.waitUntil(15_000) { history.words.values.any { it.id.startsWith("local:") } }
        compose.waitUntil(15_000) { runBlocking { local.savedCount() == 1 } }
        compose.onNodeWithText("Đã lưu sprint").assertIsDisplayed()

        compose.onNodeWithTag("nav_dictionary").performClick()
        compose.onNodeWithTag("search_input").performTextClearance()
        compose.onNodeWithText("sprint").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Nghĩa của từ").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nghĩa của từ").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("1 từ").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("saved_local_tab").assertDoesNotExist()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("sprint").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("study_saved").performClick()
        awaitTag("study_card")
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled("rate_remembered")
        compose.onNodeWithTag("rate_remembered").performClick()
        awaitTag("results_done")
        compose.onNodeWithTag("result_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("0")
        compose.onNodeWithTag("result_unrated").assertTextEquals("0")
        assertTrue(history.words.keys.all { it.startsWith("local:") })
    }

    @Test fun localDueReviewPersistsRescheduledDate() {
        val owner = "local-due-ui-${UUID.randomUUID()}"
        var day = LocalDate.of(2030, 1, 1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val local = SQLiteLocalLearningStore(context, owner) { day }
        runBlocking {
            val word = local.importEntry(entry)
            local.save(word, UUID.randomUUID().toString())
        }
        day = day.plusDays(1)
        assertTrue(runBlocking { local.due().items.size == 1 })
        assertEquals(1, runBlocking { local.saved().items.single().reviewLevel })
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, localDictionary = dictionary, localLearningStore = local) } }

        compose.onNodeWithTag("nav_vocabulary").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("1 từ").fetchSemanticsNodes().isNotEmpty() }
        val review = compose.onNodeWithText("Bắt đầu ôn")
        compose.waitUntil(15_000) {
            try { review.assertIsEnabled(); true } catch (_: AssertionError) { false }
        }
        review.performClick()
        awaitTag("review_start")
        compose.onNodeWithTag("review_start").performClick()
        awaitTag("study_card")
        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled("rate_remembered")
        compose.onNodeWithTag("rate_remembered").performClick()
        awaitTag("review_practice")
        compose.onNodeWithText("Nghe điền từ").assertIsDisplayed()
        assertTrue(runBlocking { local.due().items.isEmpty() })
        assertEquals(2, runBlocking { local.saved().items.single().reviewLevel })
        compose.onNodeWithTag("game_answer").performTextInput("sprint")
        compose.onNodeWithText("Kiểm tra").performClick()
        compose.onNodeWithTag("review_practice_continue").performClick()
        awaitTag("results_done")
        compose.onNodeWithText("1/1 từ đúng lần đầu").assertIsDisplayed()
        val reopened = SQLiteLocalLearningStore(context, owner) { day }
        assertTrue(runBlocking { reopened.due().items.isEmpty() })
    }

    @Test fun flashcardBookmarkCancelsRemovalAndSavesWithoutFlipping() {
        val owner = "bookmark-ui-${UUID.randomUUID()}"
        val device = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, owner)
        val word = runBlocking { device.importEntry(entry).also { device.save(it, "seed-bookmark") } }
        val releaseSave = CompletableDeferred<Unit>()
        val saves = AtomicInteger()
        val local = object : LocalLearningStore by device {
            override suspend fun save(word: Word, commandId: String, origin: String, studyId: String?): SavedWord {
                assertEquals("FLASHCARD", origin)
                assertTrue(studyId?.startsWith("local-session:") == true)
                saves.incrementAndGet()
                releaseSave.await()
                return device.save(word, commandId, origin, studyId)
            }
        }
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, localLearningStore = local) } }
        compose.onNodeWithTag("nav_vocabulary").performClick()
        awaitEnabled("study_saved")
        compose.onNodeWithTag("study_saved").performClick()
        val bookmark = compose.onNodeWithTag("study_bookmark")
        awaitEnabled("study_bookmark")
        bookmark.assertTextEquals("Đã lưu").performTouchInput { click() }
        awaitTag("confirm_unsave_study_word")
        compose.onNodeWithText("Tiếp tục học").performClick()
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        bookmark.assertTextEquals("Đã lưu")

        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled("rate_remembered")
        bookmark.assertTextEquals("Đã lưu").performClick()
        awaitTag("confirm_unsave_study_word")
        compose.onNodeWithTag("confirm_unsave_study_word").performClick()
        awaitEnabled("study_bookmark")
        bookmark.assertTextEquals("Lưu từ")
        compose.onNodeWithTag("flip_card").assertTextEquals("Xem mặt trước")
        assertEquals(null, runBlocking { device.savedWord(word.id) })

        bookmark.performTouchInput { doubleClick() }
        compose.waitUntil(5_000) { saves.get() == 1 }
        bookmark.assertIsNotEnabled()
        assertEquals(null, runBlocking { device.savedWord(word.id) })
        releaseSave.complete(Unit)
        awaitEnabled("study_bookmark")
        bookmark.assertTextEquals("Đã lưu")
        compose.onNodeWithTag("flip_card").assertTextEquals("Xem mặt trước")
        assertEquals(1, saves.get())
        assertTrue(runBlocking { device.savedWord(word.id) != null })
    }

    @Test fun removingDueCardContinuesToPracticeWithOnlyRatedCards() {
        val owner = "bookmark-due-ui-${UUID.randomUUID()}"
        var day = LocalDate.of(2030, 1, 1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val local = SQLiteLocalLearningStore(context, owner) { day }
        val removed = Word("a-removed", 1, "removed")
        val retained = Word("b-retained", 1, "retained")
        runBlocking {
            local.save(removed, "save-removed")
            local.save(retained, "save-retained")
        }
        day = day.plusDays(1)
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, localLearningStore = local) } }
        startDueReview()
        compose.onNodeWithTag("study_bookmark").assertTextEquals("Đã lưu").performClick()
        awaitTag("confirm_unsave_study_word")
        compose.onNodeWithTag("confirm_unsave_study_word").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText(retained.spelling).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("rate_remembered").assertDoesNotExist()
        awaitEnabled("study_bookmark")
        compose.onNodeWithTag("study_bookmark").assertTextEquals("Đã lưu")
        assertEquals(null, runBlocking { local.savedWord(removed.id) })
        assertEquals(listOf(retained.id), runBlocking { local.due().items.map { it.word.id } })

        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled("rate_remembered")
        compose.onNodeWithTag("rate_remembered").performClick()
        awaitTag("review_practice")
        compose.onNodeWithTag("game_answer").performTextInput(retained.spelling)
        compose.onNodeWithText("Kiểm tra").performClick()
        compose.onNodeWithTag("review_practice_continue").performClick()
        awaitTag("results_done")
        compose.onNodeWithText("1/1 từ đúng lần đầu").assertIsDisplayed()
        compose.onNodeWithTag("result_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_unrated").assertTextEquals("0")
    }

    @Test fun removingTheOnlyDueCardEndsWithoutARating() {
        val owner = "bookmark-last-ui-${UUID.randomUUID()}"
        var day = LocalDate.of(2030, 1, 1)
        val local = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, owner) { day }
        runBlocking { local.save(Word("last-due", 1, "last"), "seed-last") }
        day = day.plusDays(1)
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, localLearningStore = local) } }
        startDueReview()
        compose.onNodeWithTag("study_bookmark").performClick()
        awaitTag("confirm_unsave_study_word")
        compose.onNodeWithTag("confirm_unsave_study_word").performClick()
        awaitTag("results_done")
        compose.onNodeWithTag("review_practice").assertDoesNotExist()
        compose.onNodeWithTag("result_remembered").assertTextEquals("0")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("0")
        compose.onNodeWithTag("result_unrated").assertTextEquals("0")
        assertTrue(runBlocking { local.due().items.isEmpty() })
    }

    private fun startDueReview() {
        compose.onNodeWithTag("nav_vocabulary").performClick()
        val review = compose.onNodeWithText("Bắt đầu ôn")
        compose.waitUntil(15_000) { runCatching { review.assertIsEnabled() }.isSuccess }
        review.performClick()
        awaitEnabled("review_start")
        compose.onNodeWithTag("review_start").performClick()
        awaitEnabled("study_bookmark")
    }

    @Test fun quickLookupWaitsForDeviceHitAndSkipsBackend() {
        val slowDictionary = object : LocalDictionaryReader {
            override suspend fun search(query: String, limit: Int): List<LocalDictionaryEntry> {
                delay(700)
                return listOf(entry.copy(headword = "book"))
            }
            override suspend fun entry(direction: DictionaryDirection, headword: String) = entry.copy(headword = "book")
        }
        val owner = "quick-ui-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, owner)
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, owner, initialQuery = "book", quick = true, localDictionary = slowDictionary, localLearningStore = local) } }

        awaitTag("save_local_word")
        compose.onNodeWithTag("save_local_word").assertIsDisplayed()
        compose.onNodeWithTag("save_word").assertDoesNotExist()
        assertEquals(0, cloudSearches.get())
    }

    @Test fun quickLookupFallsBackToBackendOnDeviceMiss() {
        compose.setContent {
            FallenTheme { LearningApp(cloud, history, speech, "quick-miss", initialQuery = "book", quick = true, localDictionary = dictionary) }
        }

        awaitTag("save_word")
        compose.onNodeWithTag("save_word").assertIsDisplayed()
        assertEquals(1, cloudSearches.get())
    }

    @Test fun quickLookupLabelsOnlyVerifiedInflections() {
        val reader = object : LocalDictionaryReader {
            override suspend fun search(query: String, limit: Int) = listOf(entry)
            override suspend fun entry(direction: DictionaryDirection, headword: String) =
                entry.takeIf { headword == "sprints" || headword == "sprint" }
        }
        val local = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, "quick-form-${UUID.randomUUID()}")
        compose.setContent { FallenTheme { LearningApp(cloud, history, speech, "quick-form", initialQuery = "sprints", quick = true, localDictionary = reader, localLearningStore = local) } }
        awaitTag("save_local_word")
        compose.onNodeWithText("Dạng gốc của “sprints”").assertIsDisplayed()
        compose.onNodeWithTag("quick_slow").performClick().assertIsSelected()
        compose.onNodeWithTag("quick_audio_us").performClick()
        compose.onNodeWithTag("search_input").performTextClearance()
        compose.onNodeWithTag("search_input").performTextInput("spr")
        awaitTag("save_local_word")
        compose.onNodeWithText("Dạng gốc của “spr”").assertDoesNotExist()
    }
}
