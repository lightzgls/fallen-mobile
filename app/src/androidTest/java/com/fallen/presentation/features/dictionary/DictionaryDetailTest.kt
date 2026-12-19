package com.fallen.presentation.features.dictionary

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.sample.DemoLearningStore
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Word
import com.fallen.domain.port.*
import com.fallen.presentation.features.dictionary.presentLocalEntry
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import com.fallen.testing.testDictionary

class DictionaryDetailTest {
    @get:Rule val compose = createComposeRule()

    private fun complete() = LocalDictionaryEntry(
        DictionaryDirection.ENGLISH_VIETNAMESE, "complete", "[kəmˈpliːt]#;#adj,v", "đầy đủ, trọn vẹn, hoàn toàn#",
        InstrumentationRegistry.getInstrumentation().context.assets.open("dictionary/complete.html").bufferedReader().use { it.readText() },
    )

    @Test fun kalaEntryRetainsSensesExamplesAndSupplementarySections() {
        val result = presentLocalEntry(complete())
        assertEquals("[kəmˈpliːt]", result.phonetic)
        assertEquals(10, result.senses.size)
        assertEquals("tính từ", result.senses[0].label)
        assertEquals("đầy đủ, trọn vẹn, hoàn toàn", result.senses[0].text)
        assertEquals("a complete failure", result.senses[0].examples.single().text)
        assertEquals("một sự thất bại hoàn toàn", result.senses[0].examples.single().translation)
        assertEquals("động từ", result.senses[3].label)
        assertEquals("hoàn thành, làm xong", result.senses[3].text)
        assertTrue(result.senses[3].examples.isEmpty())
        assertEquals("this completes my happiness", result.senses[4].examples.single().text)
        assertEquals("Hoá học", result.senses[5].label)
        assertEquals(1, result.supplements.size)
        assertTrue(result.supplements[0].text.contains("Having all necessary"))
        assertTrue(result.englishSenses.any { it.text.contains("Having all necessary") })
        assertEquals("finished", result.related[ConnectionType.SYNONYM]?.single()?.text)
        assertEquals("unfinished", result.related[ConnectionType.ANTONYM]?.single()?.text)
        assertEquals("incompleteness", result.related[ConnectionType.WORD_FAMILY]?.single()?.text)
        assertTrue(result.related[ConnectionType.COLLOCATION].isNullOrEmpty())
    }

    @Test fun vietnameseEntryRetainsMultipleExamplePairsAndPlainTextFallback() {
        val result = presentLocalEntry(LocalDictionaryEntry(DictionaryDirection.VIETNAMESE_ENGLISH, "hoàn thành", entryHtml = """
            <div class="p10"><div><div class="m"><span>to complete &amp; finish</span></div>
            <div class="e"><a>Hoàn thành</a> nhiệm vụ</div><div class="em">Complete one's mission</div>
            <div class="e">Tôi hoàn thành công trình</div><div class="em">I finished the project</div></div></div>
        """))
        assertEquals("to complete & finish", result.senses.single().text)
        assertEquals(2, result.senses.single().examples.size)
        assertEquals("I finished the project", result.senses.single().examples[1].translation)
        val plain = presentLocalEntry(LocalDictionaryEntry(DictionaryDirection.VIETNAMESE_ENGLISH, "khác", shortMeaning = "other#", entryText = "Nội dung\\nđầy đủ"))
        assertEquals("other", plain.senses.single().text)
        assertEquals("Nội dung\nđầy đủ", plain.supplements.single().text)
    }

    @Test fun localDetailUsesNativeCardsAndCorrectPronunciationRequests() {
        val entry = complete()
        // A word saved from the old bundled dictionary opens its original entry from history.
        val owner = "detail-design-${UUID.randomUUID()}"
        val local = SQLiteLocalLearningStore(InstrumentationRegistry.getInstrumentation().targetContext, owner)
        val saved = runBlocking { local.importEntry(entry) }
        val history = object : HistoryStore {
            override suspend fun list(owner: String) = listOf(saved)
            override suspend fun record(owner: String, word: Word) = Unit
            override suspend fun clear(owner: String) = Unit
        }
        val requests = mutableListOf<Triple<String, Boolean, Boolean>>()
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) { requests += Triple(word.speechText, british, slow) }
            override fun stop() = Unit
            override fun close() = Unit
        }
        compose.setContent { FallenTheme { LearningApp(DemoLearningStore(), testDictionary, history, speech, owner, localLearningStore = local) } }
        compose.onNodeWithTag("nav_dictionary").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("complete").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("complete").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("[kəmˈpliːt]").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("[kəmˈpliːt]").assertIsDisplayed()
        compose.onNodeWithText("Nghĩa của từ").assertIsDisplayed()
        compose.onNodeWithTag("dictionary_sense_0").assertIsDisplayed()
        compose.onNodeWithTag("save_local_word").assertContentDescriptionEquals("Lưu từ")
        compose.onAllNodesWithText("complete").assertCountEquals(1)
        compose.onNodeWithText("Đang xem dữ liệu mẫu").assertDoesNotExist()
        compose.onNodeWithTag("play_pronunciation_uk").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "dictionary-detail-complete.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithTag("play_pronunciation_uk").performClick()
        compose.onNodeWithTag("play_pronunciation_slow").performClick()
        compose.onNodeWithTag("play_pronunciation_us").performClick()
        compose.runOnIdle {
            assertEquals(listOf(Triple("complete", true, false), Triple("complete", false, true)), requests)
        }
        compose.onNodeWithTag("dictionary_sense_9").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("relation_SYNONYM").performScrollTo().assertIsSelected()
        compose.onNodeWithText("finished").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("relation_ANTONYM").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("unfinished").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("finished").assertDoesNotExist()
        compose.onNodeWithTag("relation_COLLOCATION").assertDoesNotExist()
        compose.onNodeWithTag("relation_WORD_FAMILY").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("incompleteness").performScrollTo().assertIsDisplayed()
    }
}
