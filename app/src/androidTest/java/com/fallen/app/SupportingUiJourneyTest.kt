package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.core.errors.LearningException
import com.fallen.data.local.Appearance
import com.fallen.data.local.StudyPreferences
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.chat.ChatScreen
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.settings.SettingsScreen
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import kotlinx.coroutines.CompletableDeferred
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

    @Test fun settingsRemainUsableAfterChangingAppearanceAndWidgetFrequency() {
        var prefs by mutableStateOf(StudyPreferences())
        var closed = false
        compose.setContent {
            FallenTheme(darkTheme = prefs.appearance == Appearance.DARK) {
                SettingsScreen(prefs, { prefs = it(prefs) }, null) { closed = true }
            }
        }
        screenshot("new-settings")
        compose.onNodeWithText("Tự động đọc khi mở thẻ").performClick().assertIsOn()
        compose.onNodeWithText("Tối").performScrollTo().performClick()
        screenshot("new-settings-dark")
        compose.onNodeWithText("Đổi từ widget · 1 giờ").performScrollTo().performClick()
        compose.onNodeWithText("3 giờ").performClick()
        compose.onNodeWithText("Đổi từ widget · 3 giờ").performScrollTo().assertIsDisplayed()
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
        compose.waitUntil(15_000) { compose.onAllNodesWithText("5 từ phù hợp").fetchSemanticsNodes().isNotEmpty() }
        screenshot("new-practice-setup")
        compose.onNodeWithText("Bắt đầu nối nghĩa").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("word 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("word 1").performClick()
        compose.onNodeWithText("nghĩa 1").performClick()
        compose.onNodeWithText("1 / 5 cặp").assertIsDisplayed()
        screenshot("new-practice-round")
    }

    @Test fun chatCanStartAndSendAReplyWithTheNewComposer() {
        val firstReply = CompletableDeferred<Unit>()
        val retryReply = CompletableDeferred<Unit>()
        val requests = mutableListOf<Map<String, Any?>>()
        val dark = mutableStateOf(false)
        val message = "Yes, I have a reservation."
        val store = FirebaseLearningStore(LearningCallable { name, payload ->
            when (name) {
                "getPublishedDecks" -> mapOf("items" to listOf(deck))
                "getTopics" -> mapOf("items" to listOf(mapOf("id" to "hotel", "name" to "Ở khách sạn", "context" to "Đặt phòng cho chuyến đi.")))
                "getChatWords" -> mapOf("refs" to listOf(mapOf("wordId" to "reservation", "spelling" to "reservation")), "rememberedCount" to 1, "needsSupplement" to false)
                "startChat" -> mapOf("id" to "chat-1", "version" to 1,
                    "scenarioSnapshot" to mapOf("openingLine" to "Hello! Do you have a reservation?"), "referenceWordIds" to listOf("reservation"))
                "sendMessage" -> {
                    requests += payload
                    if (requests.size == 1) {
                        firstReply.await()
                        throw LearningException("UNAVAILABLE")
                    }
                    retryReply.await()
                    mapOf("turnId" to payload["turnId"], "status" to "REPLY_READY", "chatVersion" to 2, "reply" to "Welcome. May I have your name?")
                }
                "acknowledgeTurn" -> mapOf("turnId" to payload["turnId"], "chatVersion" to 3, "completedTurns" to 1)
                else -> error("Unexpected request: $name")
            }
        }, null)
        compose.setContent { FallenTheme(darkTheme = dark.value) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                ChatScreen(store) {}
            }
        } }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Ở khách sạn").fetchSemanticsNodes().isNotEmpty() }
        screenshot("new-chat-setup")
        compose.runOnIdle { dark.value = true }
        screenshot("chat-icons-setup-dark")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("chat_start").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("chat_input").fetchSemanticsNodes().isNotEmpty() }
        val sendButton = compose.onNodeWithContentDescription("Gửi")
        sendButton.assertIsNotEnabled()
        compose.onNodeWithTag("chat_input").performTextInput(message)
        sendButton.assertIsEnabled().assertIsDisplayed()
        screenshot("chat-icons-send-light")
        compose.runOnIdle { dark.value = true }
        sendButton.assertIsEnabled().assertIsDisplayed()
        screenshot("chat-icons-send-dark")
        compose.runOnIdle { dark.value = false }
        sendButton.performClick()
        sendButton.assertIsNotEnabled()
        compose.onNodeWithTag("chat_waiting_reply").assertIsDisplayed()
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText("0/15 lượt đã xác nhận").assertIsDisplayed()
        screenshot("chat-waiting-light")

        firstReply.complete(Unit)
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Thử lại").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("chat_waiting_reply").assertDoesNotExist()
        compose.runOnIdle { dark.value = true }
        compose.onNodeWithText("Thử lại").performClick()
        compose.onNodeWithTag("chat_waiting_reply").assertIsDisplayed()
        compose.onNodeWithText(message).assertIsDisplayed()
        screenshot("chat-waiting-dark")

        retryReply.complete(Unit)
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Welcome. May I have your name?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("chat_waiting_reply").assertDoesNotExist()
        compose.onAllNodesWithText(message).assertCountEquals(1)
        compose.onNodeWithText("1/15 lượt đã xác nhận").assertIsDisplayed()
        compose.onNodeWithTag("chat_input").assertIsEnabled()
        sendButton.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(2, requests.size)
            assertEquals(requests[0], requests[1])
        }
        screenshot("new-chat-conversation")
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
