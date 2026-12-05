package com.fallen.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.games.SurvivalChallenge
import com.fallen.presentation.features.games.SurvivalQuestion
import com.fallen.presentation.features.games.SurvivalQuestionInput
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SurvivalQuestionInputTest {
    @get:Rule val compose = createComposeRule()

    @Test fun spellingUsesEachTokenOnceAndRestoresIncompleteAnswer() {
        val restorer = StateRestorationTester(compose)
        val letters = listOf("t", "e", "l", "t", "r", "e")
        var id by mutableStateOf("first")
        val answers = mutableListOf<String>()
        restorer.setContent {
            FallenTheme(darkTheme = false) {
                Column {
                    SurvivalQuestionInput(
                        SurvivalQuestion(id, "MEANING", "lá thư", emptyList(), SurvivalChallenge.SPELLING, letters),
                        id, null, null, true, noSpeech, {}, { answers.add(it) },
                    )
                }
            }
        }
        val submit = compose.onNodeWithText("Ra đòn")
        val erase = compose.onNodeWithText("Xóa chữ")
        val first = compose.onNodeWithTag("survival_letter_2")
        compose.onNodeWithText("letter", ignoreCase = true, substring = true).assertDoesNotExist()
        assertProgress(0, 6)
        submit.assertIsNotEnabled()
        erase.assertIsNotEnabled()
        first.performClick().assertIsNotEnabled()
        assertProgress(1, 6)
        restorer.emulateSavedInstanceStateRestore()
        first.assertIsNotEnabled()
        assertProgress(1, 6)
        erase.performClick()
        first.assertIsEnabled()
        assertProgress(0, 6)
        listOf(2, 1, 0, 3, 5, 4).forEach { compose.onNodeWithTag("survival_letter_$it").performClick() }
        assertProgress(6, 6)
        submit.assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf("letter"), answers)
            id = "next"
        }
        assertProgress(0, 6)
        submit.assertIsNotEnabled()
    }

    @Test fun listeningFailureShowsOnlyTheSafeClue() {
        compose.setContent {
            FallenTheme(darkTheme = true) {
                Column {
                    SurvivalQuestionInput(
                        SurvivalQuestion(
                            "listening", "WORD", "Nghe từ", listOf("depart", "arrive", "wait", "visit"),
                            SurvivalChallenge.LISTEN, audioText = "depart", clue = "khởi hành",
                        ),
                        "listening", null, null, true, noSpeech, {}, {},
                    )
                }
            }
        }
        compose.onNodeWithTag("survival_clue").assertDoesNotExist()
        compose.onNodeWithText("Nghe từ").performClick()
        compose.onNodeWithTag("survival_clue").assertExists()
        compose.onNodeWithText("khởi hành").assertExists()
        compose.onAllNodesWithText("depart", ignoreCase = true, substring = true).assertCountEquals(1)
    }

    @Test fun longCommandsWrapAndRemainReachableAtLargeFontScale() {
        val options = listOf(
            "Đặt trước một phòng gần trạm xe buýt để kịp chuyến sáng hôm sau",
            "Chờ hướng dẫn viên ở lối vào trước khi bắt đầu tham quan thành phố",
            "Tìm một quầy thông tin để hỏi đường đi bộ đến nhà ga gần nhất",
            "Chuẩn bị sẵn hộ chiếu và vé trước khi đến khu vực kiểm tra hành lý",
        )
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.width(288.dp).height(320.dp).verticalScroll(rememberScrollState())) {
                        SurvivalQuestionInput(
                            SurvivalQuestion("long", "MEANING", "check in", options),
                            "long", null, null, true, noSpeech, {}, {},
                        )
                    }
                }
            }
        }
        options.forEachIndexed { index, option ->
            compose.onNodeWithTag("survival_choice_$index").performScrollTo().assertIsDisplayed().assertIsEnabled()
            val result = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(option, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            val layout = result.single()
            assertFalse("Option $index overflows ${layout.layoutInput.constraints} with ${layout.lineCount} lines", layout.hasVisualOverflow)
        }
    }

    private fun assertProgress(entered: Int, total: Int) {
        compose.onNodeWithTag("survival_spelled").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đã ghép $entered trên $total chữ"),
        )
    }

    private val noSpeech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }
}
