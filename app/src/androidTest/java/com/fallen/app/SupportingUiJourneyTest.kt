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
import com.fallen.data.local.SurvivalMotion
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechConfiguration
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
        compose.onNodeWithText("Nhanh").performScrollTo().performClick().assertIsSelected()
        assertEquals(SurvivalMotion.FAST, prefs.survivalMotion)
        compose.onNodeWithText("Giảm chuyển động").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Giảm").performScrollTo().assertIsSelected().assertIsNotEnabled()
        compose.onNodeWithText("Giảm chuyển động").performScrollTo().performClick().assertIsOff()
        compose.onNodeWithText("Nhanh").performScrollTo().assertIsSelected()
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
        var dark by mutableStateOf(false)
        val store = FirebaseLearningStore(LearningCallable { name, payload ->
            when (name) {
                "getPublishedDecks" -> mapOf("items" to listOf(deck))
                "getEligibleGameSource" -> {
                    val source = payload["source"] as Map<*, *>
                    mapOf("count" to if (source["wordSetId"] == "travel") 3 else 5)
                }
                "startGame" -> mapOf("game" to mapOf("id" to "game-1", "version" to 1),
                    "firstRound" to mapOf("id" to "round-1", "order" to 1, "questions" to (1..5).map {
                        mapOf("id" to "word-$it", "wordCopy" to mapOf("spelling" to "word $it",
                            "meaningId" to "meaning-$it", "meaning" to "nghĩa $it"))
                    }))
                else -> error("Unexpected request: $name")
            }
        }, null)
        compose.setContent { FallenTheme(darkTheme = dark) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                GameScreen(store, speech) {}
            }
        } }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("5 từ phù hợp").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nối nghĩa").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Nghe điền từ").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithText("Kho cá nhân").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu nối nghĩa").assertIsDisplayed().assertIsEnabled()
        screenshot("practice-setup-light")
        compose.runOnIdle { dark = true }
        screenshot("practice-setup-dark")

        compose.onNodeWithText("Kho cá nhân").performClick()
        compose.onNodeWithText("Chọn nguồn từ").assertIsDisplayed()
        compose.onNodeWithText("Du lịch").performClick()
        compose.onNodeWithText("Có 3 từ phù hợp, cần ít nhất 5.").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu nối nghĩa").assertIsNotEnabled()

        compose.onNodeWithText("Du lịch").performClick()
        compose.onNodeWithText("Kho cá nhân").performClick()
        compose.onNodeWithText("5 từ phù hợp").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu nối nghĩa").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("word 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("word 1").performScrollTo().performClick()
        compose.onNodeWithText("nghĩa 1").performScrollTo().performClick()
        compose.onNodeWithText("1 / 5 cặp").assertIsDisplayed()
        screenshot("new-practice-round")
    }

    @Test fun listeningSetupShowsEligibilityAndUsesSelectedVoice() {
        var dark by mutableStateOf(false)
        var voiceSent: Any? = null
        var failFirstCheck = true
        val ukSpeech = object : SpeechPlayer by speech {
            override fun configuration(british: Boolean, slow: Boolean) =
                if (british) SpeechConfiguration("en-GB", "test-engine", "test-voice", 1f) else null
        }
        val store = FirebaseLearningStore(LearningCallable { name, payload ->
            when (name) {
                "getPublishedDecks" -> mapOf("items" to listOf(deck))
                "getEligibleGameSource" -> {
                    if (failFirstCheck) {
                        failFirstCheck = false
                        throw LearningException("UNAVAILABLE")
                    }
                    val source = payload["source"] as Map<*, *>
                    val count = when {
                        payload["mode"] == "MATCH_MEANINGS" -> 5
                        source["wordSetId"] == "travel" -> 2
                        else -> 0
                    }
                    mapOf("count" to count)
                }
                "startGame" -> {
                    assertEquals("LISTEN_AND_TYPE", payload["mode"])
                    voiceSent = (payload["ttsConfig"] as Map<*, *>)["locale"]
                    mapOf(
                        "game" to mapOf("id" to "game-2", "version" to 1),
                        "firstRound" to mapOf("id" to "round-2", "order" to 1, "questions" to listOf(
                            mapOf("id" to "word-1", "wordCopy" to mapOf(
                                "spelling" to "journey", "meaningId" to "meaning-1", "meaning" to "hành trình",
                            )),
                        )),
                    )
                }
                else -> error("Unexpected request: $name")
            }
        }, null)
        compose.setContent { FallenTheme(darkTheme = dark) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                GameScreen(store, ukSpeech) {}
            }
        } }
        compose.onNodeWithText("Thử lại").assertIsDisplayed().performClick()
        compose.onNodeWithText("Nghe điền từ").performClick().assertIsSelected()
        compose.onNodeWithText("Nguồn này chưa có từ có âm thanh.").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu nghe điền từ").assertIsNotEnabled()
        compose.onNodeWithText("Kho cá nhân").assertIsDisplayed().performClick()
        compose.onNodeWithText("Du lịch").performClick()
        compose.onNodeWithText("Du lịch").assertIsDisplayed()
        compose.onNodeWithText("2 từ phù hợp").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu nghe điền từ").assertIsDisplayed().assertIsEnabled()
        screenshot("practice-listen-light")
        compose.runOnIdle { dark = true }
        screenshot("practice-listen-dark")

        compose.onNodeWithText("Bắt đầu nghe điền từ").performClick()
        compose.onNodeWithText("Thiết bị chưa có giọng đọc phù hợp.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Anh–Anh").performScrollTo().performClick()
        compose.onNodeWithText("Bắt đầu nghe điền từ").performClick()
        compose.onNodeWithText("hành trình").assertIsDisplayed()
        compose.runOnIdle { assertEquals("en-GB", voiceSent) }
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
