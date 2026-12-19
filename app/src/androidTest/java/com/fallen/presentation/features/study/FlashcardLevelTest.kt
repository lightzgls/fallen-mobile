package com.fallen.presentation.features.study

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.database.LocalLearningCodec
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordLevel
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.theme.StudyTheme
import com.fallen.testing.testSavedWords
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashcardLevelTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val word = Word("journey", 1, "journey", "/ˈdʒɜːni/", listOf(Meaning("journey-1", "noun", "hành trình")))

    private val silent = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test fun levelIsShownOnBothFacesAndHiddenWhenUnknown() {
        val owner = "flashcard-level-${UUID.randomUUID()}"
        lateinit var model: StudySessionViewModel
        compose.runOnUiThread {
            model = StudySessionViewModel(
                testSavedWords(DemoLearningStore(), owner, SQLiteLocalLearningStore(context, owner)), silent, owner,
            )
        }
        val shown = mutableStateOf(word.copy(level = WordLevel.C2))
        val back = mutableStateOf(false)
        compose.setContent {
            StudyTheme { FlashcardFace(shown.value, StudyUiState(), model, back.value, Modifier.size(320.dp, 480.dp)) }
        }
        compose.onNodeWithTag("flashcard_level").assertIsDisplayed().assertContentDescriptionEquals("Trình độ CEFR C2")
        compose.runOnIdle { back.value = true }
        compose.onNodeWithTag("flashcard_level").assertIsDisplayed()
        compose.runOnIdle { shown.value = word }
        compose.onNodeWithTag("flashcard_level").assertDoesNotExist()
    }

    @Test fun levelSurvivesLocalStorage() {
        WordLevel.entries.forEach { level ->
            assertEquals(level, LocalLearningCodec.readWord(LocalLearningCodec.word(word.copy(level = level))).level)
        }
        assertEquals(null, LocalLearningCodec.readWord(LocalLearningCodec.word(word)).level)
    }

    @Test fun bundledContentKnowsLevelsByMeaning() = runBlocking {
        val content = LearningGraph.get(context).topicContent
        val pack = content.pack(content.topics().firstOrNull()?.id.orEmpty(), emptyList(), emptySet())
        assumeNotNull(pack)
        val expected = pack!!.candidates.take(20).associate { it.word.meanings.single().id to it.level.name }
        assertEquals(expected, pack.candidates.take(20).associate { it.word.meanings.single().id to it.word.level?.name })
        assertEquals(expected, content.levels(expected.keys + "missing").mapValues { it.value.name })
    }
}
