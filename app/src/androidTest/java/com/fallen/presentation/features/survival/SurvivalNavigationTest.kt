package com.fallen.presentation.features.survival

import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fallen.data.preferences.PreferencesFile
import com.fallen.domain.model.GUEST_OWNER
import org.json.JSONObject
import org.junit.Assert.assertNotEquals
import com.fallen.app.MainActivity

/** A guest's Journey through the real app: leaving, coming back and a recreated activity keep the same question. */
class SurvivalNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** Debug builds ask for this to reach a local backend; the system dialog would cover the app. */
    @Before fun allowLocalNetwork() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val permission = "android.permission.ACCESS_LOCAL_NETWORK"
        val packages = instrumentation.targetContext.packageManager
        if (runCatching { packages.getPermissionInfo(permission, 0) }.isSuccess) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
        }
    }

    @Test fun guestJourneyKeepsItsQuestionAcrossScreensAndRestarts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        graph.auth().signOut()
        graph.onboardingDrafts.save(GUEST_OWNER, graph.onboardingDrafts.read(GUEST_OWNER))
        val preferences = PreferencesFile.get(context, "endless_offline")
        runBlocking { preferences.commit { remove("journey:$GUEST_OWNER") } }
        fun saved() = preferences.string("journey:$GUEST_OWNER")
        fun question() = JSONObject(checkNotNull(saved())).getJSONObject("question")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                if (BuildConfig.SHOW_ENVIRONMENT_PICKER) click(hasText("Kết nối Firebase Emulator"), scroll = false)
                openJourney()
                waitFor(hasTestTag("survival_start") and isEnabled())
                compose.onNodeWithTag("survival_entry_resume").assertDoesNotExist()
                click(hasTestTag("survival_close_mode"))
                click(hasTestTag("survival_entry_guide"))
                compose.onNodeWithText("Cách chơi").assertIsDisplayed()
                click(hasText("Đóng"), scroll = false)

                click(hasTestTag("survival_mode_journey"))
                click(hasTestTag("survival_start"))
                waitFor(hasText("Chọn nâng cấp"))
                val offered = SemanticsMatcher("an offered upgrade") {
                    it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("survival_upgrade_") == true
                } and hasClickAction()
                compose.waitUntil(20_000) { compose.onAllNodes(offered and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
                compose.onAllNodes(offered and isEnabled()).onFirst().performScrollTo().performClick()
                click(hasTestTag("survival_attack"))
                val instruction = hasTestTag("survival_instruction")
                waitFor(instruction)
                val asked = checkNotNull(saved())

                scenario.recreate()
                waitFor(instruction)
                compose.onNodeWithContentDescription("Đòn đã chọn: Tấn Công").performScrollTo().assertIsDisplayed()
                assertEquals(asked, saved())
                compose.onNodeWithContentDescription("Quay lại").performClick()
                waitFor(hasTestTag("survival_mode_journey"))
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

                openJourney()
                click(hasTestTag("survival_entry_resume"))
                waitFor(instruction)
                assertEquals(asked, saved())
                if (question().getString("kind") != "SPELLING") {
                    click(hasTestTag("survival_choice_${question().getInt("correctChoice")}"))
                    compose.waitUntil(20_000) { saved() != asked }
                    assertEquals(1, JSONObject(checkNotNull(saved())).getInt("correct"))
                    // Back waits for the turn that is playing.
                    compose.waitUntil(20_000) { compose.onAllNodes(instruction).fetchSemanticsNodes().isEmpty() }
                }
                compose.onNodeWithContentDescription("Quay lại").performClick()

                click(hasTestTag("survival_mode_journey"))
                val first = JSONObject(checkNotNull(saved())).getString("id")
                click(hasTestTag("survival_start"))
                waitFor(hasText("Bắt đầu hành trình mới?"))
                click(hasTestTag("survival_cancel_restart"), scroll = false)
                assertEquals(first, JSONObject(checkNotNull(saved())).getString("id"))
                click(hasTestTag("survival_start"))
                click(hasTestTag("survival_confirm_restart"), scroll = false)
                waitFor(hasText("Chọn nâng cấp"))
                assertNotEquals(first, JSONObject(checkNotNull(saved())).getString("id"))
            }
        } finally {
            runBlocking { preferences.commit { remove("journey:$GUEST_OWNER") } }
        }
    }

    private fun openJourney() {
        click(hasTestTag("home_choose_practice"))
        click(hasTestTag("home_survival"))
        click(hasTestTag("survival_mode_journey"))
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            compose.waitUntil(20_000) { compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        } catch (failure: Throwable) {
            throw AssertionError("Missing ${matcher.description}\n" + compose.onAllNodes(isRoot()).onLast().printToString(), failure)
        }
    }

    private fun click(matcher: SemanticsMatcher, scroll: Boolean = true) {
        val enabled = matcher and isEnabled()
        waitFor(enabled)
        val node = compose.onNode(enabled)
        if (scroll) node.performScrollTo()
        node.performClick()
    }
}
