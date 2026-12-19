package com.fallen.presentation.features.study

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.database.LocalLearningCodec
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.study.FlashcardFace
import com.fallen.presentation.features.study.StudySessionViewModel
import com.fallen.presentation.features.study.StudyUiState
import com.fallen.presentation.theme.StudyTheme
import com.fallen.testing.testSavedWords
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SampleFlashcardImageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun breakfastShowsPhoneticsAndPhotoOnBothFaces() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        val fixture = JSONObject(context.assets.open("sample-data/device.json").bufferedReader().use { it.readText() })
        val rows = fixture.getJSONArray("words")
        val item = (0 until rows.length()).map { rows.getJSONObject(it) }.first { it.getString("spelling") == "breakfast" }
        val sample = LocalLearningCodec.readWord(item)
        assertTrue(sample.phonetic.isNotBlank())
        assertTrue(sample.meanings.first().image?.contains("sample-photo-word-") == true)
        val word = sample.copy(image = "asset://figma/418d4.png")
        val back = mutableStateOf(false)
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        lateinit var model: StudySessionViewModel
        compose.runOnUiThread {
            model = StudySessionViewModel(testSavedWords(graph.demoStore, "demo-learner", graph.localLearning("demo-learner")), speech, "demo-learner")
        }
        compose.setContent { StudyTheme { FlashcardFace(word, StudyUiState(), model, back.value, Modifier.fillMaxSize()) } }
        compose.onNodeWithText(word.phonetic).assertIsDisplayed()
        compose.onNodeWithTag("flashcard_image").assertIsDisplayed()
        compose.runOnIdle { back.value = true }
        // The answer face shows the phonetics and the part of speech on one line.
        compose.onNodeWithText(word.phonetic, substring = true).assertIsDisplayed()
        compose.onNodeWithTag("flashcard_image").assertIsDisplayed()
    }
}
