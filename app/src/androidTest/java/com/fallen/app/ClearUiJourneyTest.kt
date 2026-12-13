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
import com.fallen.core.errors.LearningException
import com.fallen.data.store.DemoLearningStore
import com.fallen.presentation.components.Header
import com.fallen.presentation.features.home.PracticeModeSection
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
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getDashboard" -> { dashboardLoads++; mapOf(
                    "asOfDay" to day.toString(), "dueCount" to 2,
                    "today" to mapOf("totalCount" to 4), "studyStreak" to 3,
                    "learnedCount" to 12, "matchBest" to 5, "listenBest" to 3,
                    "recentSets" to listOf(mapOf("wordSetId" to recent.id)),
                ) }
                "getChart" -> {
                    val from = LocalDate.parse(payload["from"] as String)
                    val to = LocalDate.parse(payload["to"] as String)
                    mapOf("items" to generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map {
                        mapOf("dayKey" to it.toString(), "learnedCount" to if (it <= day.minusDays(7)) 9 else 12)
                    }.toList())
                }
                "getHeatmap" -> mapOf("items" to emptyList<Any>())
                "getDayActivity" -> mapOf("totalCount" to 0, "flashcardCount" to 0,
                    "srsCount" to 0, "matchCount" to 0, "listenCount" to 0)
                else -> error("Unexpected request: $name")
            }
        }
        val store = TodayStore(callable)
        var matches = 0
        var listens = 0
        var reviews = 0
        compose.setContent {
            var statistics by remember { mutableStateOf<LocalDate?>(null) }
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Header("Hôm nay")
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        TodayDashboard(store, { reviews++ }, {}, { statistics = it })
                        PracticeModeSection(onMatch = { matches++ }, onListen = { listens++ }, onChat = null, onSurvival = null)
                    }
                }
                if (statistics != null) StatsScreen(store.stats, statistics!!) { statistics = null }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_choose_practice").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_growth_toggle").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("+3 từ trong 7 ngày qua").assertExists()
        compose.onNodeWithTag("home_growth_toggle").performScrollTo().performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_growth_chart").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("home_growth_chart").performScrollTo().performTouchInput { click(centerLeft) }
        compose.onNodeWithTag("home_growth_selection").assertTextEquals("1 tháng 11 · tổng 9 từ đã học")
        compose.onNodeWithTag("home_next_action").performScrollTo().performClick()
        assertEquals(1, reviews)
        compose.onNodeWithText("Hiện nghĩa").assertDoesNotExist()
        compose.onNodeWithText("Những từ bạn vừa lưu").assertDoesNotExist()
        compose.onNodeWithTag("home_choose_practice").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Nối nghĩa").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, matches)
        compose.onNodeWithTag("home_choose_practice").performScrollTo().performClick()
        compose.onNodeWithText("Nghe điền từ").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, listens)
        compose.onNodeWithText("Hoạt động trong 365 ngày").assertDoesNotExist()
        screenshot("clear-home")
        compose.onNodeWithText("Thống kê").performScrollTo().performClick()
        compose.onNodeWithText("Hoạt động trong 365 ngày").performScrollTo().assertIsDisplayed()
        screenshot("clear-statistics")
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_choose_practice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("home_choose_practice").performScrollTo().assertIsDisplayed()
        assertEquals(1, dashboardLoads)
    }

    @Test fun failedHistoryLeavesNewLearnerActionAndPracticeAvailable() {
        val store = TodayStore(LearningCallable { name, _ ->
            when (name) {
                "getDashboard" -> mapOf("asOfDay" to "2026-11-24", "dueCount" to 0, "learnedCount" to 0)
                "getChart" -> throw LearningException("UNAVAILABLE")
                else -> error("Unexpected request: $name")
            }
        })
        var explorations = 0
        var reviews = 0
        compose.setContent {
            FallenTheme(darkTheme = true) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    TodayDashboard(store, { reviews++ }, { explorations++ }, {})
                    PracticeModeSection(onMatch = {}, onListen = {}, onChat = null, onSurvival = null)
                }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Tải lại biểu đồ").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Bước tiếp theo").assertDoesNotExist()
        compose.onNodeWithText("Khởi động").assertDoesNotExist()
        compose.onNodeWithText("Chọn chủ đề").performScrollTo().performClick()
        assertEquals(1, explorations)
        assertEquals(0, reviews)
        compose.onNodeWithTag("home_choose_practice").performScrollTo().assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            val surface = if (name == "clear-statistics") compose.onNodeWithTag("statistics_screen") else compose.onRoot()
            surface.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
