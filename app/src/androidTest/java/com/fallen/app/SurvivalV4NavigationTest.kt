package com.fallen.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import com.fallen.presentation.features.games.SurvivalChallenge
import com.fallen.presentation.features.games.SurvivalV4Store
import com.fallen.presentation.features.games.SurvivalWriteJournal
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SurvivalV4NavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun resumesAfterDictionaryLookupAndRefreshesWritesFromAnotherClient() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("survivalV4Firebase") == "true")
        check(BuildConfig.USE_FIREBASE_EMULATORS && BuildConfig.FIREBASE_PROJECT_ID == "demo-fallen")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        val owner = firebase {
            graph.account.register("navigation-${UUID.randomUUID()}@example.test", UUID.randomUUID().toString())
            graph.account.ensureProfile("Kiểm thử điều hướng")
            checkNotNull(graph.account.uid)
        }
        try {
            assertTrue(firebase { graph.history.vocabularyLookupIds(owner) }.isEmpty())
            val store = SurvivalV4Store(graph.callable(), SurvivalWriteJournal(context, "v4:$owner"))
            val otherClient = SurvivalV4Store(graph.callable(), SurvivalWriteJournal(context, "v4-other:$owner"))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                if (BuildConfig.SHOW_ENVIRONMENT_PICKER) click(hasText("Kết nối Firebase Emulator"), scroll = false)
                click(hasTestTag("onboarding_skip"), scroll = false)
                click(hasText("Hôm nay"), scroll = false)
                click(hasTestTag("home_choose_practice"))
                click(hasText("Nối nghĩa"))
                waitFor(hasText("Trò chơi ôn từ"))
                click(hasTestTag("open_survival_v4"))
                waitFor(hasTestTag("v4_mode_journey") and isEnabled())
                compose.onNodeWithText("Cách chơi").assertDoesNotExist()
                click(hasTestTag("v4_entry_guide"))
                compose.onNodeWithText("Cách chơi").assertIsDisplayed()
                compose.onNodeWithText("Năng lượng và Bão Từ").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Mỗi lần Tấn Công hoặc Đỡ Đòn thành công cộng 1 năng lượng.", substring = true)
                    .performScrollTo().assertIsDisplayed()
                click(hasText("Đóng"), scroll = false)
                compose.onNodeWithText("Cách chơi").assertDoesNotExist()
                click(hasTestTag("v4_mode_journey"))
                waitFor(hasTestTag("v4_start") and isEnabled())
                compose.onNodeWithTag("v4_entry_resume").assertDoesNotExist()
                click(hasTestTag("v4_close_mode"))
                scenario.moveToState(Lifecycle.State.STARTED)
                val started = firebase { otherClient.start() }
                scenario.moveToState(Lifecycle.State.RESUMED)
                waitFor(hasTestTag("v4_mode_journey") and isEnabled())
                compose.onNodeWithText("Tiếp tục").assertDoesNotExist()
                compose.onNodeWithText("Ải ", substring = true).assertDoesNotExist()
                compose.onNodeWithText("Trận ", substring = true).assertDoesNotExist()
                compose.onNodeWithText("${started.heroHp.toInt()} HP", substring = true).assertDoesNotExist()
                click(hasTestTag("v4_entry_guide"))
                compose.onNodeWithText("Cách chơi").assertIsDisplayed()
                click(hasText("Đóng"), scroll = false)
                click(hasTestTag("v4_mode_journey"))
                compose.onNodeWithText("Tiếp tục").assertIsDisplayed()
                click(hasTestTag("v4_entry_resume"))
                waitFor(hasText("Chọn nâng cấp"))
                compose.onNodeWithTag("v4_start").assertDoesNotExist()
                assertEquals(started, firebase { store.latest() })
                val option = checkNotNull(started.draft).options.first()
                click(hasTestTag("v4_upgrade_${option.id}"))
                waitFor(hasTestTag("v4_guard") and isEnabled())
                val beforeLookup = firebase { checkNotNull(store.latest()) }
                click(hasTestTag("v4_guard"))
                waitFor(hasTestTag("v4_lookup"))
                compose.onNodeWithText("Hành trình đã lưu").performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("v4_attack").assertIsNotEnabled()
                assertEquals(beforeLookup, firebase { store.latest() })

                click(hasTestTag("v4_lookup"))
                waitFor(hasTestTag("search_input"))
                scenario.recreate()
                waitFor(hasTestTag("v4_resume"))
                val search = compose.onNodeWithTag("search_input")
                search.performTextInput("station")
                search.performImeAction()
                click(hasTestTag("word_station"), scroll = false)
                compose.waitUntil(20_000) { "station" in firebase { graph.history.vocabularyLookupIds(owner) } }
                click(hasTestTag("v4_resume"), scroll = false)
                waitFor(hasTestTag("v4_guard") and isEnabled())
                assertEquals(beforeLookup, firebase { store.latest() })

                click(hasTestTag("v4_guard"))
                val instruction = hasTestTag("survival_instruction")
                waitFor(instruction)
                val saved = firebase { checkNotNull(store.latest()) }
                val question = checkNotNull(saved.question)
                assertTrue(saved.upgrades.any { it.id == option.id })
                assertEquals(SurvivalChallenge.SPELLING, question.challenge)
                click(hasTestTag("survival_letter_0"))
                click(hasTestTag("survival_letter_1"))
                val draft = hasTestTag("survival_spelled") and
                    SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đã ghép 2 trên ${question.letters.size} chữ")
                waitFor(draft)

                scenario.recreate()
                waitFor(instruction)
                waitFor(draft)
                compose.onNodeWithContentDescription("Đòn đã chọn: Đỡ Đòn").performScrollTo().assertIsDisplayed()
                assertEquals(saved, firebase { store.latest() })
                compose.onNodeWithContentDescription("Quay lại").performClick()
                waitFor(hasTestTag("v4_mode_journey"))
                compose.onNodeWithContentDescription("Quay lại").performClick()
                waitFor(hasText("Trò chơi ôn từ"))
                click(hasTestTag("open_survival_v4"))
                click(hasTestTag("v4_mode_journey"))
                click(hasTestTag("v4_entry_resume"))
                waitFor(instruction)
                waitFor(draft)
                compose.onNodeWithContentDescription("Đòn đã chọn: Đỡ Đòn").performScrollTo().assertIsDisplayed()
                if (question.challenge != SurvivalChallenge.LISTEN) {
                    compose.onNodeWithTag("survival_prompt").performScrollTo().assertIsDisplayed()
                    compose.onNodeWithText(question.prompt).assertIsDisplayed()
                }
                assertEquals(saved, firebase { store.latest() })

                scenario.moveToState(Lifecycle.State.STARTED)
                val answered = firebase { otherClient.answer(saved, question.id, "station", responseMs = 100) }
                assertEquals(saved.version + 1, answered.version)
                assertEquals(saved.answers + 1, answered.answers)
                assertEquals(true, answered.feedback?.correct)
                scenario.moveToState(Lifecycle.State.RESUMED)
                waitFor(hasTestTag("v4_attack") and isEnabled())
                compose.onNodeWithText("Chính xác").assertDoesNotExist()
                compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
                compose.onNodeWithTag("survival_instruction").assertDoesNotExist()
                compose.onNodeWithTag("survival_spelled").assertDoesNotExist()
                compose.onNodeWithTag("v4_playback").assertDoesNotExist()

                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitFor(hasTestTag("v4_mode_journey"))
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitFor(hasText("Trò chơi ôn từ"))
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitFor(hasText("Hôm nay"))
                compose.onNodeWithTag("open_survival_v4").assertDoesNotExist()
                click(hasTestTag("home_choose_practice"))
                click(hasText("Sinh tồn từ vựng"))
                click(hasTestTag("v4_mode_journey"))
                click(hasTestTag("v4_entry_resume"))
                waitFor(hasTestTag("v4_attack") and isEnabled())
                compose.onNodeWithContentDescription("Quay lại").performClick()
                waitFor(hasTestTag("v4_mode_journey"))
                compose.onNodeWithContentDescription("Quay lại").performClick()
                waitFor(hasText("Hôm nay"))
                compose.onNodeWithText("Trò chơi ôn từ").assertDoesNotExist()
                assertEquals(answered, firebase { store.latest() })
                click(hasTestTag("home_choose_practice"))
                click(hasText("Sinh tồn từ vựng"))
                click(hasTestTag("v4_mode_journey"))
                click(hasTestTag("v4_start"))
                waitFor(hasText("Bắt đầu hành trình mới?"))
                val restartDialog = compose.onNodeWithTag("v4_restart_dialog").assertIsDisplayed()
                click(hasTestTag("v4_cancel_restart"), scroll = false)
                restartDialog.assertDoesNotExist()
                compose.onNodeWithTag("v4_entry_resume").assertIsDisplayed()
                assertEquals(answered, firebase { store.latest() })
                click(hasTestTag("v4_start"))
                waitFor(hasText("Bắt đầu hành trình mới?"))
                click(hasTestTag("v4_confirm_restart"), scroll = false)
                waitFor(hasText("Chọn nâng cấp"))
                restartDialog.assertDoesNotExist()
                val restarted = firebase { checkNotNull(store.latest()) }
                assertTrue(restarted.id != answered.id)
                assertEquals(0, restarted.wins)
            }
        } finally {
            firebase { graph.history.clear(owner) }
            graph.auth().signOut()
        }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(20_000) { compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
    }

    private fun click(matcher: SemanticsMatcher, scroll: Boolean = true) {
        val enabled = matcher and isEnabled()
        waitFor(enabled)
        val node = compose.onNode(enabled)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun <T> firebase(operation: suspend () -> T): T = runBlocking { withTimeout(20_000) { operation() } }
}
