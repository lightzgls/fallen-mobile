package com.fallen.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.games.GameMode
import com.fallen.presentation.features.games.GameQuestion
import com.fallen.presentation.features.games.GameRepository
import com.fallen.presentation.features.games.GameResult
import com.fallen.presentation.features.games.GameRound
import com.fallen.presentation.features.games.GameSession
import com.fallen.presentation.features.games.GameViewModel
import com.fallen.presentation.features.games.ListenGameRound
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class ListenAnswerOverflowTest {
    @get:Rule val compose = createComposeRule()

    private class FakeListenRepository(private val question: GameQuestion) : GameRepository {
        override suspend fun decks() = listOf(Deck("d1", "r1", "Đi đây, đi đó"))
        override suspend fun eligible(mode: GameMode, deck: Deck?) = 1
        override suspend fun start(id: String, mode: GameMode, deck: Deck?, voice: SpeechConfiguration?) =
            GameSession("s1", 1, GameRound("r1", 1, listOf(question)))
        override suspend fun next(id: String, game: GameSession, voice: SpeechConfiguration?) = game
        override suspend fun save(
            id: String,
            game: GameSession,
            reason: String,
            first: List<Map<String, Any?>>,
            completion: List<Map<String, Any?>>,
        ) = game
        override suspend fun end(id: String, game: GameSession, cancelRound: Boolean) =
            GameResult(0, 0, 0, 0, null, 0)
    }

    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun listenGameRoundBlocksOverflowHighlightsLastSlotRedAndClearsOnDelete() {
        val question = GameQuestion("q1", "require", emptyList(), "m1", "yêu cầu", null, "verb")
        val viewModel = GameViewModel(FakeListenRepository(question), GameMode.LISTEN_AND_TYPE)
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
        compose.onNodeWithTag("listen_overflow_warning").assertIsDisplayed()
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

    @Test fun listenGameRoundRespectsLongestAlternativeAndClampsPasteInDarkMode() {
        val question = GameQuestion("q2", "color", listOf("colour"), "m2", "màu sắc", null, "noun")
        val viewModel = GameViewModel(FakeListenRepository(question), GameMode.LISTEN_AND_TYPE)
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

        // Pasting longer text clamps to 6 chars (longest alternative) and shows warning
        answerField.performTextReplacement("colours")
        compose.waitForIdle()
        assertEquals("colour", viewModel.answer)
        compose.onNodeWithTag("listen_overflow_warning").assertIsDisplayed()
        compose.onNodeWithText("Đã đạt tối đa 6 chữ cái, không thể nhập thêm.").assertIsDisplayed()
    }
}
