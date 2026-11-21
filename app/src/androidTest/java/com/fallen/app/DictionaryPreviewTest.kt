package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.BuildConfig
import com.fallen.data.local.dictionary.DictionaryPreview
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.ConnectionType
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DictionaryPreviewTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun convertedManifestWorksInTheInstalledApp() {
        assumeTrue(BuildConfig.DICTIONARY_PREVIEW && !BuildConfig.FORMATTED_DICTIONARY_PREVIEW)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preview = DictionaryPreview.load(context)
        val word = preview.words.single { it.spelling == "complete" }
        assertEquals(10, word.meanings.size)
        assertEquals("hoàn thành, xong", word.meanings[1].text)
        assertTrue(word.related.getValue(ConnectionType.SYNONYM).first().text.contains("finished"))
        assertTrue(word.related.getValue(ConnectionType.ANTONYM).first().text.contains("unfinished"))
        assertTrue(word.related.getValue(ConnectionType.WORD_FAMILY).first().text.contains("completion"))
        assertTrue(word.related[ConnectionType.COLLOCATION].isNullOrEmpty())
        assertEquals(word, LocalLearningCodec.readWord(LocalLearningCodec.word(word)))

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitTag("search_input")
            compose.onNodeWithTag("search_input").performTextInput("complete")
            awaitTag("word_${word.id}")
            compose.onNodeWithTag("word_${word.id}").performClick()
            awaitTag("save_word")
            compose.onNodeWithText(word.meanings.first().text).assertExists()
            File(context.getExternalFilesDir(null), "dictionary-preview-complete.png").outputStream().use { output ->
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            for (type in ConnectionType.entries) {
                compose.onNodeWithTag("relation_${type.name}").performScrollTo().performClick().assertIsSelected()
                val groups = word.related[type].orEmpty()
                val expected = groups.firstOrNull()?.text ?: "Chưa có dữ liệu cho mục này."
                compose.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
                if (groups.isNotEmpty()) {
                    File(context.getExternalFilesDir(null), "dictionary-preview-${type.name.lowercase()}.png").outputStream().use { output ->
                        compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, output)
                    }
                }
            }
            compose.onNodeWithTag("save_word").performScrollTo().performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Đã lưu complete").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("nav_vocabulary").performClick()
            awaitTag("study_saved")
            compose.onNodeWithTag("study_saved").performClick()
            awaitTag("study_card")
            compose.onNodeWithTag("flip_card").performClick()
            compose.waitUntil(5_000) {
                runCatching { compose.onNodeWithTag("rate_remembered").assertIsEnabled() }.isSuccess
            }
            compose.onNodeWithTag("rate_remembered").performClick()
        }
    }

    private fun awaitTag(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
}
