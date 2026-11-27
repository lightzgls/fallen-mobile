package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.domain.model.StudySource
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.model.Word
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.games.SurvivalScreen
import com.fallen.presentation.theme.FallenTheme
import com.google.android.gms.tasks.Tasks
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SurvivalBackendJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun startsFromGamesAndCanWinOrLoseWithTheTravelDeck() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        assertEquals(12, words.size)
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        var survival by mutableStateOf(false)
        var dark by mutableStateOf(false)
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {}
            override fun stop() {}
            override fun close() {}
        }

        compose.setContent {
            FallenTheme(darkTheme = dark) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    if (survival) SurvivalScreen(store) { survival = false }
                    else GameScreen(store, speech, onSurvival = { survival = true }) {}
                }
            }
        }
        click("Sinh tồn từ vựng")
        await("Có 0 từ phù hợp, cần ít nhất 12.")
        compose.onNodeWithText("Vào ải").assertIsNotEnabled()
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Vào ải")

        repeat(15) { index ->
            if (index == 0) {
                awaitTag("survival_explorer")
                capture("survival-start")
            }
            if (index == 10) {
                await("Boss Rồng Rêu", substring = true)
                compose.onNodeWithText("Boss Rồng Rêu", substring = true).assertIsDisplayed()
                compose.onNodeWithTag("survival_choice_3").assertIsDisplayed()
                capture("survival-boss-light")
                compose.runOnIdle { dark = true }
                capture("survival-boss-dark")
            }
            val expectedFeedback = when (index) {
                0 -> "Mất 1 tim"
                1 -> "Gây 20 sát thương"
                3 -> "Combo 3 · Thưởng 50 XP"
                9 -> "Sắp gặp Boss Rồng Rêu"
                14 -> "Đòn kết liễu"
                else -> null
            }
            answer(index !in setOf(0, 5, 10), spellings, meanings, finished = index == 14, expectedFeedback)
        }
        await("Đã hạ Boss Rồng Rêu")
        await("12 / 15 câu đúng", substring = true)
        await("Từ cần luyện lại")
        click("Xem hoạt động ngày chơi")
        await("Sinh tồn từ vựng: ", substring = true)
        compose.onNodeWithText("Sinh tồn từ vựng: ", substring = true).assertIsDisplayed()
        capture("survival-day-stats", compose.onNodeWithTag("statistics_screen"))
        compose.onNode(
            hasContentDescription("Quay lại") and hasAnyAncestor(hasTestTag("statistics_screen")),
        ).performClick()
        await("Đã hạ Boss Rồng Rêu")
        click("Đổi bộ từ")
        await("12 từ phù hợp")
        click("Vào ải")
        repeat(3) { index -> answer(false, spellings, meanings, finished = index == 2) }
        await("Đã hết tim")
        await("0 / 3 câu đúng", substring = true)
        click("Luyện lại từ sai")
        await("Từ 1 / 3")
        repeat(3) { index -> answer(index != 0, spellings, meanings, finished = index == 2) }
        await("Đã luyện lại các từ sai")
        await("2 / 3 câu đúng")
        await("Còn 1 từ cần luyện lại.")
        capture("survival-review-result")
        click("Luyện lại từ sai")
        await("Từ 1 / 1")
        await("journey")
        answer(true, spellings, meanings, finished = true)
        await("Bạn đã luyện đúng tất cả từ sai.")
        click("Chơi tiếp · Ải 2")
        await("Sinh tồn · Ải 2")
        await("Vòng 1 / 3 · Quái Rêu")
        await("station")
    }

    private fun answer(
        correct: Boolean,
        spellings: Map<String, String>,
        meanings: Map<String, String>,
        finished: Boolean,
        expectedFeedback: String? = null,
    ) {
        awaitTag("survival_prompt")
        val prompt = compose.onNodeWithTag("survival_prompt").fetchSemanticsNode()
            .config[SemanticsProperties.Text].single().text
        val right = spellings[prompt] ?: meanings.getValue(prompt)
        val choices = (0..3).map {
            compose.onNodeWithTag("survival_choice_$it").fetchSemanticsNode()
                .config[SemanticsProperties.Text].single().text
        }
        val index = if (correct) choices.indexOf(right) else choices.indexOfFirst { it != right }
        require(index >= 0)
        compose.onNodeWithTag("survival_choice_$index").performScrollTo().performClick()
        if (!correct) await("Đáp án đúng là $right.")
        if (expectedFeedback != null) {
            await(expectedFeedback)
            compose.onNodeWithText(expectedFeedback).assertIsDisplayed()
        }
        if (expectedFeedback == "Sắp gặp Boss Rồng Rêu") {
            compose.onNodeWithText("Hồi 1 tim khi vào Boss.").assertIsDisplayed()
            capture("survival-boss-entry")
        }
        click(if (finished) "Xem kết quả" else "Tiếp tục", scroll = false)
    }

    private fun click(label: String, scroll: Boolean = true) {
        val action = hasText(label) and isEnabled() and hasClickAction()
        compose.waitUntil(20_000) { compose.onAllNodes(action).fetchSemanticsNodes().size == 1 }
        val node = compose.onNode(action)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun await(label: String, substring: Boolean = false) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitTag(tag: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
