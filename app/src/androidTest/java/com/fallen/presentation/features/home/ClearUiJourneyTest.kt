package com.fallen.presentation.features.home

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
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.Dashboard
import com.fallen.presentation.components.Header
import com.fallen.presentation.features.home.PracticeModeSection
import com.fallen.presentation.features.home.TodayDashboard
import com.fallen.presentation.features.stats.StatsScreen
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.TestToday
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ClearUiJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun practiceStaysVisibleAndStatisticsHasItsOwnScreen() {
        val day = LocalDate.of(2026, 11, 24)
        val store = TestToday(Dashboard(day, due = 2, remembered = 12, history = listOf(ChartDay(day, 12))))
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
                        PracticeModeSection(onMatch = { matches++ }, onListen = { listens++ }, onSurvival = null)
                    }
                }
                if (statistics != null) StatsScreen(store.stats, statistics!!) { statistics = null }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_choose_practice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Thống kê").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("home_next_action").performScrollTo().performClick()
        assertEquals(1, reviews)
        compose.onNodeWithText("Hiện nghĩa").assertDoesNotExist()
        compose.onNodeWithText("Những từ bạn vừa lưu").assertDoesNotExist()
        compose.onNodeWithTag("home_choose_practice").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("home_match").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, matches)
        compose.onNodeWithTag("home_choose_practice").performScrollTo().performClick()
        compose.onNodeWithText("Nghe điền từ").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, listens)
        compose.onNodeWithText("Chưa có hoạt động").assertDoesNotExist()
        screenshot("clear-home")
        compose.onNodeWithText("Thống kê").performScrollTo().performClick()
        compose.onNodeWithText("Chưa có hoạt động").performScrollTo().assertIsDisplayed()
        screenshot("clear-statistics")
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_choose_practice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("home_choose_practice").performScrollTo().assertIsDisplayed()
        assertEquals(1, store.loads)
    }

    @Test fun newLearnerCanExploreAndPractice() {
        val store = TestToday(Dashboard(LocalDate.of(2026, 11, 24), due = 0, remembered = 0, history = emptyList()))
        var explorations = 0
        var reviews = 0
        compose.setContent {
            FallenTheme(darkTheme = true) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    TodayDashboard(store, { reviews++ }, { explorations++ }, {})
                    PracticeModeSection(onMatch = {}, onListen = {}, onSurvival = null)
                }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("home_next_action").fetchSemanticsNodes().isNotEmpty() }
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
