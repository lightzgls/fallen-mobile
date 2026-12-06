package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.local.Appearance
import com.fallen.data.local.StudyPreferences
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.presentation.features.chat.ChatScreen
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.games.ListenAnswer
import com.fallen.presentation.features.settings.SettingsScreen
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SupportingUiJourneyTest {
    @get:Rule val compose = createComposeRule()
    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {}
        override fun stop() {}
        override fun close() {}
    }
    private val deck = mapOf("id" to "travel", "publishedRevisionId" to "travel-r1",
        "name" to "Du lịch", "topic" to "Du lịch", "wordCount" to 8)

    @Test fun listenAnswerHasOneAccessibleEditableName() {
        var answer by mutableStateOf(TextFieldValue())
        compose.setContent { FallenTheme(darkTheme = false) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                ListenAnswer(
                    value = answer,
                    length = 4,
                    enabled = true,
                    wrong = false,
                    modifier = Modifier,
                    onCheck = {},
                    onChange = { answer = it },
                )
            }
        } }

        compose.onNodeWithText("Câu trả lời").assertIsDisplayed()
        compose.onNodeWithTag("game_answer")
            .assertContentDescriptionEquals("Câu trả lời")
            .assert(hasSetTextAction())
            .performTouchInput { click() }
            .assertIsFocused()
            .performTextInput("word")
        compose.onNodeWithTag("game_answer").assertTextEquals("word")
        compose.onNodeWithText("w").assertDoesNotExist()
    }

    @Test fun settingsRemainUsableAfterChangingAppearanceAndWidgetFrequency() {
        var prefs by mutableStateOf(StudyPreferences())
        var closed = false
        val heard = mutableListOf<Boolean>()
        val settingsSpeech = object : SpeechPlayer by speech {
            override fun configuration(british: Boolean, slow: Boolean) =
                SpeechConfiguration(if (british) "en-GB" else "en-US", "test-engine", "test-voice", 1f)

            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
                heard += british
            }
        }
        compose.setContent {
            FallenTheme(darkTheme = prefs.appearance == Appearance.DARK) {
                SettingsScreen(prefs, { prefs = it(prefs) }, null, settingsSpeech) { closed = true }
            }
        }
        screenshot("new-settings")
        compose.onNodeWithText("Nghe thử").performClick()
        compose.onNodeWithText("Anh–Mỹ").performClick().assertIsSelected()
        compose.onNodeWithText("Nghe thử").performClick()
        compose.runOnIdle {
            assertEquals(listOf(true, false), heard)
            assertEquals(false, prefs.britishAccent)
        }
        compose.onNodeWithText("Tự đọc từ mới").performClick().assertIsOn()
        compose.onNodeWithText("Tắt").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Nhắc học").performClick()
        compose.onNodeWithText("Nhắc mỗi ngày").assertIsNotEnabled()
        compose.onNodeWithText("Nhắc học").performClick()
        compose.onNodeWithText("Giảm chuyển động").assertDoesNotExist()
        compose.onNodeWithText("Tối").performScrollTo().performClick()
        screenshot("new-settings-dark")
        compose.onNodeWithText("Tần suất đổi từ widget").performScrollTo().performClick()
        compose.onNodeWithText("3 giờ", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("3 giờ", substring = false).performScrollTo().assertIsDisplayed()
        assertEquals(180, prefs.widgetMinutes)
        compose.onNodeWithContentDescription("Quay lại").performClick()
        assertEquals(true, closed)
    }

    @Test fun practiceSetupCanStartMatchingFromPersonalWords() {
        val store = FirebaseLearningStore(LearningCallable { name, _ ->
            when (name) {
                "getPublishedDecks" -> mapOf("items" to listOf(deck))
                "getEligibleGameSource" -> mapOf("count" to 5)
                "startGame" -> mapOf("game" to mapOf("id" to "game-1", "version" to 1),
                    "firstRound" to mapOf("id" to "round-1", "order" to 1, "questions" to (1..5).map {
                        mapOf("id" to "word-$it", "wordCopy" to mapOf("spelling" to "word $it",
                            "meaningId" to "meaning-$it", "meaning" to "nghĩa $it"))
                    }))
                else -> error("Unexpected request: $name")
            }
        }, null)
        compose.setContent { FallenTheme(darkTheme = false) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) { GameScreen(store, speech) {} }
        } }
        compose.onNodeWithText("Kho cá nhân").performScrollTo().performClick()
        compose.onNodeWithText("Chọn nguồn từ").assertIsDisplayed()
        compose.onAllNodesWithText("Kho cá nhân").onLast().performClick()
        compose.onNodeWithText("Chọn nguồn từ").assertDoesNotExist()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("5 từ phù hợp").fetchSemanticsNodes().isNotEmpty() }
        screenshot("new-practice-setup")
        compose.onNodeWithText("Bắt đầu nối nghĩa").assertIsDisplayed().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("word 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("word 1").performClick()
        compose.onNodeWithText("nghĩa 1").performClick()
        compose.onNodeWithText("1 / 5 cặp").assertIsDisplayed()
        screenshot("new-practice-round")
    }

    @Test fun chatCanStartAndSendAReplyWithTheNewComposer() {
        val store = FirebaseLearningStore(LearningCallable { name, payload ->
            when (name) {
                "getPublishedDecks" -> mapOf("items" to listOf(deck))
                "getTopics" -> mapOf("items" to listOf(mapOf("id" to "hotel", "name" to "Ở khách sạn", "context" to "Đặt phòng cho chuyến đi.")))
                "getChatWords" -> mapOf("refs" to listOf(mapOf("wordId" to "reservation", "spelling" to "reservation")), "rememberedCount" to 1, "needsSupplement" to false)
                "startChat" -> mapOf("id" to "chat-1", "version" to 1,
                    "scenarioSnapshot" to mapOf("openingLine" to "Hello! Do you have a reservation?"), "referenceWordIds" to listOf("reservation"))
                "sendMessage" -> mapOf("turnId" to payload["turnId"], "status" to "REPLY_READY", "chatVersion" to 2, "reply" to "Welcome. May I have your name?")
                "acknowledgeTurn" -> mapOf("turnId" to payload["turnId"], "chatVersion" to 3, "completedTurns" to 1)
                else -> error("Unexpected request: $name")
            }
        }, null)
        compose.setContent { FallenTheme(darkTheme = false) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) { ChatScreen(store) {} }
        } }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Ở khách sạn").fetchSemanticsNodes().isNotEmpty() }
        screenshot("new-chat-setup")
        compose.onNodeWithTag("chat_start").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("chat_input").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("chat_input").performTextInput("Yes, I have a reservation.")
        compose.onNodeWithContentDescription("Gửi").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Welcome. May I have your name?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1/15 lượt đã xác nhận").assertIsDisplayed()
        compose.onNodeWithTag("chat_input").assertIsEnabled()
        screenshot("new-chat-conversation")
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
