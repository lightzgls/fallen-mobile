package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.DemoLearningStore
import com.fallen.presentation.components.Header
import com.fallen.presentation.features.home.TodayDashboard
import com.fallen.presentation.features.home.TodayStore
import com.fallen.presentation.features.stats.StatsScreen
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ClearUiJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun practiceStaysVisibleAndStatisticsHasItsOwnScreen() {
        val decks = DemoLearningStore()
        val recent = runBlocking { decks.decks().first() }
        val day = LocalDate.of(2026, 11, 20)
        var dashboardLoads = 0
        val callable = LearningCallable { name, _ ->
            when (name) {
                "getDashboard" -> { dashboardLoads++; mapOf(
                    "asOfDay" to day.toString(), "dueCount" to 2,
                    "today" to mapOf("totalCount" to 4), "studyStreak" to 3,
                    "learnedCount" to 12, "matchBest" to 5, "listenBest" to 3,
                    "recentSets" to listOf(mapOf("wordSetId" to recent.id)),
                ) }
                "getChart", "getHeatmap" -> mapOf("items" to emptyList<Any>())
                "getDayActivity" -> mapOf("totalCount" to 0, "flashcardCount" to 0,
                    "srsCount" to 0, "matchCount" to 0, "listenCount" to 0)
                else -> error("Unexpected request: $name")
            }
        }
        val store = TodayStore(callable, decks)
        var matches = 0
        compose.setContent {
            var statistics by remember { mutableStateOf<LocalDate?>(null) }
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Header("Hôm nay")
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        TodayDashboard(store, {}, {}, { matches++ }, {}, { statistics = it })
                    }
                }
                if (statistics != null) StatsScreen(store.stats, statistics!!) { statistics = null }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Nối nghĩa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nối nghĩa").assertIsDisplayed().performClick()
        assertEquals(1, matches)
        compose.onNodeWithText("Nghe điền từ").assertIsDisplayed()
        compose.onNodeWithText("Hoạt động trong 365 ngày").assertDoesNotExist()
        screenshot("clear-home")
        compose.onNodeWithText("Thống kê").performClick()
        compose.onNodeWithText("Hoạt động trong 365 ngày").performScrollTo().assertIsDisplayed()
        screenshot("clear-statistics")
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Nối nghĩa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nối nghĩa").assertIsDisplayed()
        assertEquals(1, dashboardLoads)
    }

    @Test fun homeUsesTheDueCountFromTheStoreThatStartsReview() {
        val decks = DemoLearningStore()
        val recent = runBlocking { decks.decks().first() }
        val store = TodayStore(LearningCallable { _, _ ->
            mapOf(
                "asOfDay" to "2026-11-23", "dueCount" to 4, "studyStreak" to 0,
                "learnedCount" to 0, "matchBest" to 0, "listenBest" to 0,
                "recentSets" to listOf(mapOf("wordSetId" to recent.id)),
            )
        }, decks)
        val localDue = mutableIntStateOf(1)
        var openedDeckId: String? = null
        compose.setContent {
            FallenTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                    TodayDashboard(
                        store, {}, { openedDeckId = it.id }, {}, {}, {},
                        onDiscover = {}, localDue = localDue.intValue,
                    )
                }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText(recent.name).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1", substring = false).assertIsDisplayed()
        compose.onNodeWithText("4", substring = false).assertDoesNotExist()
        compose.runOnIdle { localDue.intValue = 0 }
        compose.onNodeWithText("Bắt đầu ôn").assertDoesNotExist()
        compose.onNodeWithText("Tiếp tục học").performClick()
        assertEquals(recent.id, openedDeckId)
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            val surface = if (name == "clear-statistics") compose.onNodeWithTag("statistics_screen") else compose.onRoot()
            surface.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
