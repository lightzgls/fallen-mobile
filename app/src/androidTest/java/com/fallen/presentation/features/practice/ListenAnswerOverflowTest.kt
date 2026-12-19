package com.fallen.presentation.features.practice

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import com.fallen.domain.model.GameAnswer
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.GameQuestion
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.practice.GameViewModel
import com.fallen.presentation.features.practice.ListenGameRound
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.TestGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class ListenAnswerOverflowTest {
    @get:Rule val compose = createComposeRule()

    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun listenGameRoundBlocksOverflowHighlightsLastSlotRedAndClearsOnDelete() {
        val question = GameQuestion("q1", "require", "m1", "yêu cầu", "verb")
        val viewModel = GameViewModel(TestGames(rounds = arrayOf(listOf(question))), GameMode.LISTEN_AND_TYPE)
        compose.waitUntil(5_000) { viewModel.ready }
        viewModel.start(SpeechConfiguration("en-US", "eng", "voice", 1.0f))
        compose.waitUntil(5_000) { viewModel.game != null }

        compose.setContent {
            FallenTheme(darkTheme = false) {
                val round = viewModel.game!!.round
                ListenGameRound(viewModel, round, speech, canAct = true, onBack = {}, onStop = {})
            }
        }

        val answerField = compose.onNodeWithTag("game_answer")
        answerField.performClick()
        (0..6).forEach { index ->
            compose.onNodeWithTag("listen_slot_$index", useUnmergedTree = true).assertIsDisplayed()
        }
        compose.onAllNodesWithTag("listen_slot_7", useUnmergedTree = true).fetchSemanticsNodes().let {
            assertEquals(0, it.size)
        }

        // Fill exact 7 characters: no overflow warning and still exactly 7 slots
        answerField.performTextInput("require")
        compose.waitForIdle()
        assertEquals("require", viewModel.answer)
        compose.onNodeWithTag("listen_overflow_warning").assertDoesNotExist()
        assertEquals(0, compose.onAllNodesWithTag("listen_slot_7", useUnmergedTree = true).fetchSemanticsNodes().size)

        // Try typing an 8th character: blocked at 7 chars, last slot marked overflow, warning shown
        answerField.performTextInput("s")
        compose.waitForIdle()
        assertEquals("require", viewModel.answer)
        assertEquals(0, compose.onAllNodesWithTag("listen_slot_7", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithTag("listen_overflow_warning").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đã đạt tối đa 7 chữ cái, không thể nhập thêm.").assertIsDisplayed()

        val lastSlotSemantics = compose.onNodeWithTag("listen_slot_6", useUnmergedTree = true).fetchSemanticsNode().config
        assertEquals("Đã đạt giới hạn ký tự", lastSlotSemantics[SemanticsProperties.StateDescription])
        val prevSlotSemantics = compose.onNodeWithTag("listen_slot_5", useUnmergedTree = true).fetchSemanticsNode().config
        assertFalse(prevSlotSemantics.contains(SemanticsProperties.StateDescription))

        // Delete 1 char -> overflow warning and red state clear
        answerField.performKeyInput { pressKey(Key.Backspace) }
        compose.waitForIdle()
        assertEquals("requir", viewModel.answer)
        compose.onNodeWithTag("listen_overflow_warning").assertDoesNotExist()
        val clearedLastSlot = compose.onNodeWithTag("listen_slot_6", useUnmergedTree = true).fetchSemanticsNode().config
        assertFalse(clearedLastSlot.contains(SemanticsProperties.StateDescription))
    }

    @Test fun listenGameRoundClampsPasteInDarkMode() {
        val question = GameQuestion("q2", "colour", "m2", "màu sắc", "noun")
        val viewModel = GameViewModel(TestGames(rounds = arrayOf(listOf(question))), GameMode.LISTEN_AND_TYPE)
        compose.waitUntil(5_000) { viewModel.ready }
        viewModel.start(SpeechConfiguration("en-US", "eng", "voice", 1.0f))
        compose.waitUntil(5_000) { viewModel.game != null }

        compose.setContent {
            FallenTheme(darkTheme = true) {
                val round = viewModel.game!!.round
                ListenGameRound(viewModel, round, speech, canAct = true, onBack = {}, onStop = {})
            }
        }

        val answerField = compose.onNodeWithTag("game_answer")
        answerField.performTextReplacement("colour")
        compose.waitForIdle()
        assertEquals("colour", viewModel.answer)
        compose.onNodeWithTag("listen_overflow_warning").assertDoesNotExist()

        // Pasting longer text clamps to the 6 letters and shows the warning
        answerField.performTextReplacement("colours")
        compose.waitForIdle()
        assertEquals("colour", viewModel.answer)
        compose.onNodeWithTag("listen_overflow_warning").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đã đạt tối đa 6 chữ cái, không thể nhập thêm.").assertIsDisplayed()
    }

    @Test fun hintsStayInsideSlotsAndEmptyChecksDoNotCountAsAttempts() {
        val short = GameQuestion("short", "go", "m1", "đi", "verb")
        val long = GameQuestion("long", "journey", "m2", "hành trình", "noun")
        val repository = TestGames(rounds = arrayOf(listOf(short), listOf(long)))
        val viewModel = GameViewModel(repository, GameMode.LISTEN_AND_TYPE)
        compose.waitUntil(5_000) { viewModel.ready }
        viewModel.start(SpeechConfiguration("en-US", "eng", "voice", 1.0f))
        compose.waitUntil(5_000) { viewModel.game != null }

        compose.setContent {
            FallenTheme(darkTheme = false) {
                ListenGameRound(
                    viewModel,
                    viewModel.game!!.round,
                    speech,
                    canAct = !viewModel.busy,
                    onBack = {},
                    onStop = {},
                )
            }
        }

        val answerField = compose.onNodeWithTag("game_answer")
        val check = compose.onNodeWithText("Kiểm tra")
        val hint = compose.onNodeWithText("Gợi ý")
        val prompt = compose.onNodeWithText("Hãy nhập đáp án")

        check.assertIsEnabled().performClick()
        prompt.assertIsDisplayed()
        answerField.assertIsFocused()
        compose.onNodeWithText("Gợi ý 0/3").assertDoesNotExist()

        hint.performScrollTo().performClick()
        compose.onNodeWithText("g", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("o", useUnmergedTree = true).assertDoesNotExist()
        hint.performScrollTo().performClick()
        compose.onNodeWithText("o", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        hint.assertIsNotEnabled()
        compose.onNodeWithText("Bắt đầu bằng:", substring = true).assertDoesNotExist()
        check.assertIsEnabled().performClick()
        prompt.assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("", viewModel.answer)
            assertFalse(viewModel.roundSaved)
        }

        answerField.performTextReplacement("x")
        prompt.assertDoesNotExist()
        compose.onNodeWithText("g", useUnmergedTree = true).assertDoesNotExist()
        answerField.performTextReplacement("")
        compose.onNodeWithText("g", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        answerField.performTextReplacement("go")
        check.performClick()
        compose.waitUntil(5_000) { viewModel.roundSaved }
        compose.runOnIdle {
            assertEquals(listOf(GameAnswer("short", correct = true, hinted = true)), repository.answers)
        }

        compose.onNodeWithText("Tiếp tục").performClick()
        compose.onNodeWithText("Lượt 2").assertIsDisplayed()
        compose.onNodeWithText("g", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, viewModel.hintLevel) }

        listOf("j", "o", "u").forEach { character ->
            hint.assertIsEnabled().performScrollTo().performClick()
            compose.onNodeWithText(character, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
        hint.assertIsNotEnabled()
        compose.onNodeWithText("r", useUnmergedTree = true).assertDoesNotExist()
    }
}
