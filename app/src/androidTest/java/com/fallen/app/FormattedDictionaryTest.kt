package com.fallen.app

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.BuildConfig
import com.fallen.data.local.dictionary.FormattedKalaDictionary
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.port.DictionaryDirection
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class FormattedDictionaryTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun fullDatabasePreservesBothDirectionsRelationsAndMultipleExamples() = runBlocking {
        assumeTrue(BuildConfig.FORMATTED_DICTIONARY_PREVIEW)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dictionary = FormattedKalaDictionary(context)
        val bookResults = dictionary.search("book")
        val book = bookResults.first { it.headword == "book" && it.direction == DictionaryDirection.ENGLISH_VIETNAMESE }
        assertTrue(book.phonetic.isNotBlank())
        assertTrue(book.formattedWord!!.meanings.any { it.partOfSpeech.isNotBlank() })
        assertTrue(bookResults.any { it.headword != "book" })
        val complete = dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "complete")!!
        val word = complete.formattedWord!!
        assertEquals(10, word.meanings.size)
        assertTrue(word.related.getValue(ConnectionType.SYNONYM).first().text.contains("finished"))
        assertTrue(word.related.getValue(ConnectionType.WORD_FAMILY).first().text.contains("completion"))
        assertTrue(word.supplements.isEmpty())
        assertTrue(word.englishMeanings.isNotEmpty())
        assertTrue(word.forms.any { it.spelling == "completed" && it.label == "quá khứ" })
        assertEquals(complete, LocalLearningCodec.readEntry(LocalLearningCodec.entry(complete)))
        assertEquals("run", dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "runs")?.headword)
        assertEquals("ran", dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "ran")?.headword)
        for (spelling in listOf("electricity", "photosynthesis", "computer")) {
            assertTrue(dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, spelling)!!.formattedWord!!.meanings.isNotEmpty())
        }
        assertTrue(dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "electricity")!!.formattedWord!!.meanings.any { it.examples.size > 1 })
        val vietnamese = dictionary.entry(DictionaryDirection.VIETNAMESE_ENGLISH, "chạy")!!
        assertTrue(vietnamese.formattedWord!!.meanings.isNotEmpty())
        assertTrue(dictionary.search("chạy").any { it.direction == DictionaryDirection.VIETNAMESE_ENGLISH && it.headword == "chạy" })
        val local = SQLiteLocalLearningStore(context, "formatted-test-${UUID.randomUUID()}")
        val imported = local.importEntry(complete)
        assertEquals(word.meanings, imported.meanings)
        assertEquals(word.related, local.word(imported.id).related)
        SQLiteDatabase.openDatabase(File(context.noBackupFilesDir, "kala-formatted-${BuildConfig.DICTIONARY_DATABASE_ID}.sqlite").path,
            null, SQLiteDatabase.OPEN_READONLY).use { database ->
            for ((direction, count) in listOf("av" to 170839, "va" to 49006)) {
                database.rawQuery("SELECT count(*) FROM source_entry WHERE direction=?", arrayOf(direction)).use {
                    assertTrue(it.moveToFirst()); assertEquals(count, it.getInt(0))
                }
            }
        }
    }

    @Test fun completeShowsTypedWordFormsAndEnglishSensesWithoutAnExtraTextBlock() {
        assumeTrue(BuildConfig.FORMATTED_DICTIONARY_PREVIEW)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitTag("search_input")
            compose.onNodeWithTag("search_input").performTextInput("complete")
            awaitTag("local_ENGLISH_VIETNAMESE:complete")
            compose.onNodeWithTag("local_ENGLISH_VIETNAMESE:complete").performClick()
            awaitTag("dictionary_word_forms")
            compose.onNodeWithTag("dictionary_word_forms").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Thông tin bổ sung").assertDoesNotExist()
            File(context.getExternalFilesDir(null), "structured-word-forms.png").outputStream().use { output ->
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            compose.onNodeWithTag("dictionary_english_sense_0").performScrollTo().assertIsDisplayed()
            File(context.getExternalFilesDir(null), "structured-english-meanings.png").outputStream().use { output ->
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, output)
            }
        }
    }

    @Test fun wordsOutsideTheSampleOpenAndStudyInTheRealApp() {
        assumeTrue(BuildConfig.FORMATTED_DICTIONARY_PREVIEW)
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitTag("search_input")
            compose.onNodeWithTag("search_input").performTextInput("electricity")
            awaitTag("local_ENGLISH_VIETNAMESE:electricity")
            compose.onNodeWithTag("local_ENGLISH_VIETNAMESE:electricity").performClick()
            awaitTag("save_local_word")
            compose.onNodeWithText("Nghĩa của từ").assertIsDisplayed()
            compose.onNodeWithTag("save_local_word").performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Đã lưu electricity").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("nav_vocabulary").performClick()
            awaitTag("study_saved")
            compose.onNodeWithTag("study_saved").performClick()
            awaitTag("study_card")
            compose.onNodeWithTag("flip_card").performClick()
            compose.waitUntil(5_000) { runCatching { compose.onNodeWithTag("rate_remembered").assertIsEnabled() }.isSuccess }
            compose.onNodeWithTag("rate_remembered").performClick()
        }
    }

    private fun awaitTag(tag: String) = compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
}
