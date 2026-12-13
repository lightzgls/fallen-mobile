package com.fallen.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedSessionSource
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.presentation.features.home.PracticeModeSection
import com.fallen.presentation.features.home.RecommendedSessionCard
import com.fallen.presentation.features.home.RecommendedSessionUiState
import com.fallen.presentation.features.home.TodayPrioritizedActions
import com.fallen.presentation.features.home.VocabularyGrowth
import com.fallen.presentation.features.stats.ChartDay
import com.fallen.presentation.features.stats.StatsScreen
import com.fallen.presentation.features.stats.StatsStore
import com.fallen.presentation.theme.FallenTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TodayStatsUxTest {
    @get:Rule val compose = createComposeRule()

    @Test fun recommendedSessionCardCoversAllStatesAndDynamicDuration() {
        val words = (1..10).map { i ->
            RecommendedWordItem(
                wordId = "w-$i",
                wordVersion = 1,
                releaseId = "r1",
                spelling = "word$i",
                meaningId = "m-$i",
                partOfSpeech = "noun",
                meaningText = "nghĩa $i",
                level = CefrLevel.A2,
                isChallenge = i == 1,
            )
        }
        val session = RecommendedSession(
            id = "rec-1",
            title = "Du lịch hằng ngày",
            topicId = "travel",
            topicLabel = "Du lịch",
            level = CefrLevel.A2,
            releaseId = "r1",
            items = words,
            generatedAtMillis = 1000L,
            effectiveLevel = CefrLevel.B1,
            adaptationSummary = AdaptationSummary(
                reasonLabel = "Đã điều chỉnh theo nhịp ôn",
                effectiveLevel = CefrLevel.B1,
            ),
        )
        var uiState by mutableStateOf(RecommendedSessionUiState(loading = true))
        var refreshCalls by mutableIntStateOf(0)
        val densityDp = compose.density.density

        compose.setContent {
            FallenTheme(darkTheme = true) {
                RecommendedSessionCard(
                    uiState = uiState,
                    onStartNow = {},
                    onRefresh = { refreshCalls++ },
                )
            }
        }

        compose.onNodeWithText("Đang chuẩn bị buổi học gợi ý...").assertIsDisplayed()

        uiState = RecommendedSessionUiState(error = "Mất kết nối.")
        compose.onNodeWithText("Mất kết nối.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(1, refreshCalls)

        uiState = RecommendedSessionUiState()
        compose.onNodeWithText("Chưa có buổi học gợi ý").assertIsDisplayed()
        compose.onNodeWithText("Làm mới gợi ý").performClick()
        assertEquals(2, refreshCalls)

        uiState = RecommendedSessionUiState(
            session = session,
            source = RecommendedSessionSource.CACHED,
            offlineFallback = true,
        )
        compose.onNodeWithText("B1 · 10 từ · 6 phút").assertIsDisplayed()
        compose.onNodeWithTag("recommended_adaptation_badge").assertIsDisplayed()
        compose.onNodeWithTag("recommended_offline_badge").assertIsDisplayed()
        compose.onNodeWithText("word1 · thử thách").assertIsDisplayed()
        val refreshBounds = compose.onNodeWithTag("recommended_refresh").fetchSemanticsNode().boundsInRoot
        assertTrue("Refresh button height >= 48dp", refreshBounds.height >= 47.5f * densityDp)
    }

    @Test fun vocabularyGrowthSupportsHorizontalScrubSinglePointAndDarkScaling() {
        val today = LocalDate.of(2026, 11, 20)
        val multiHistory = (1..20).map { day ->
            ChartDay(LocalDate.of(2026, 11, day), 1230 + day)
        }
        var history by mutableStateOf<List<ChartDay>?>(multiHistory)
        var failed by mutableStateOf(false)
        var statsClicks by mutableIntStateOf(0)
        var retries by mutableIntStateOf(0)
        val densityDp = compose.density.density

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                        VocabularyGrowth(
                            today = today,
                            total = 1250,
                            history = history,
                            failed = failed,
                            onRetry = { retries++ },
                            onStatistics = { statsClicks++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("1250").assertIsDisplayed()
        compose.onNodeWithText("+7 từ trong 7 ngày qua").assertIsDisplayed()
        compose.onNodeWithTag("home_growth_toggle").assertIsDisplayed()
        compose.onNodeWithTag("home_growth_sparkline", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home_growth_chart").assertDoesNotExist()

        val toggleBounds = compose.onNodeWithTag("home_growth_toggle").fetchSemanticsNode().boundsInRoot
        assertTrue("Growth toggle height >= 48dp", toggleBounds.height >= 47.5f * densityDp)
        val statsBounds = compose.onNodeWithText("Thống kê").fetchSemanticsNode().boundsInRoot
        assertTrue("Stats button height >= 48dp", statsBounds.height >= 47.5f * densityDp)
        compose.onNodeWithText("Thống kê").performClick()
        assertEquals(1, statsClicks)

        compose.onNodeWithTag("home_growth_toggle").performClick()
        compose.onNodeWithTag("home_growth_chart").assertIsDisplayed()
        compose.onNodeWithTag("home_growth_selection").assertTextEquals("Hôm nay · tổng 1250 từ đã học")
        compose.onNodeWithTag("home_growth_chart").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("home_growth_selection").assertTextEquals("1 tháng 11 · tổng 1231 từ đã học")

        history = listOf(ChartDay(today, 1250))
        compose.onNodeWithTag("home_growth_chart").assertIsDisplayed()

        failed = true
        val retryBounds = compose.onNodeWithText("Tải lại biểu đồ").fetchSemanticsNode().boundsInRoot
        assertTrue("Retry button height >= 48dp", retryBounds.height >= 47.5f * densityDp)
        compose.onNodeWithText("Tải lại biểu đồ").performClick()
        assertEquals(1, retries)
    }

    @Test fun statsScreenSupportsWeekStripDataBrushingAndDarkBreakdown() {
        val today = LocalDate.of(2026, 11, 20)
        val yesterday = today.minusDays(1)
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getChart" -> mapOf(
                    "items" to (0L..6L).map { offset ->
                        val d = today.minusDays(6 - offset)
                        mapOf("dayKey" to d.toString(), "learnedCount" to if (d == today) 4 else 0)
                    },
                )
                "getHeatmap" -> mapOf(
                    "items" to (0L..364L).map { offset ->
                        val d = today.minusDays(364 - offset)
                        val count = when (d) {
                            today -> 12
                            yesterday -> 0
                            else -> 2
                        }
                        mapOf("dayKey" to d.toString(), "totalCount" to count)
                    },
                )
                "getDayActivity" -> {
                    val dayKey = payload["dayKey"] as String
                    if (dayKey == today.toString()) {
                        mapOf(
                            "totalCount" to 12,
                            "flashcardCount" to 6,
                            "srsCount" to 3,
                            "matchCount" to 2,
                            "listenCount" to 1,
                            "survivalCount" to 0,
                        )
                    } else {
                        mapOf(
                            "totalCount" to 0,
                            "flashcardCount" to 0,
                            "srsCount" to 0,
                            "matchCount" to 0,
                            "listenCount" to 0,
                            "survivalCount" to 0,
                        )
                    }
                }
                else -> error("Unexpected request: $name")
            }
        }
        val store = StatsStore(callable)
        val densityDp = compose.density.density

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                FallenTheme(darkTheme = true) {
                    StatsScreen(store = store, day = today, onBack = {})
                }
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("stats_week_strip").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("12 hoạt động").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Thẻ từ: 6 đánh giá").performScrollTo().assertIsDisplayed()

        val prevBounds = compose.onNodeWithText("‹ Ngày trước").fetchSemanticsNode().boundsInRoot
        assertTrue("Prev day button height >= 48dp", prevBounds.height >= 47.5f * densityDp)

        compose.onNodeWithTag("stats_choose_day").performScrollTo().performClick()
        capture("activity_calendar", "calendar")
        val targetDay = compose.onNodeWithTag("calendar_$yesterday")
        val bounds = targetDay.fetchSemanticsNode().boundsInRoot
        assertTrue("Calendar target >= 48dp", minOf(bounds.width, bounds.height) >= 47.5f * densityDp)
        targetDay.performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Không có hoạt động trong ngày này.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("stats_choose_day").performScrollTo().performClick()
        compose.onNodeWithTag("calendar_$today").performClick()
        compose.onNodeWithText("12 hoạt động").performScrollTo().assertIsDisplayed()

        capture("statistics_screen", "stats")
        val yesterdaySelector = "Chọn tuần ${yesterday.format(formatter)}"
        val weekCellBounds = compose.onNodeWithContentDescription(yesterdaySelector).fetchSemanticsNode().boundsInRoot
        assertTrue("Week strip day height >= 48dp", weekCellBounds.height >= 47.5f * densityDp)
        compose.onNodeWithContentDescription(yesterdaySelector).performScrollTo().performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Không có hoạt động trong ngày này.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Không có hoạt động trong ngày này.").performScrollTo().assertIsDisplayed()
    }

    private fun capture(tag: String, name: String) {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun largeTextCalendarUsesRowsAndNavigatesAcrossYearBoundary() {
        val active = LocalDate.of(2026, 1, 1)
        val previous = active.minusDays(1)
        val days = listOf(
            com.fallen.presentation.features.stats.HeatmapDay(previous, 4),
            com.fallen.presentation.features.stats.HeatmapDay(active, 0),
        )
        var selected: LocalDate? = null
        compose.setContent {
            FallenTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                    com.fallen.presentation.features.stats.ActivityCalendar(days, active, {}) { selected = it }
                }
            }
        }
        compose.onNodeWithText("01/01/2026 · 0 hoạt động").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tháng trước").performClick()
        compose.onNodeWithText("31/12/2025 · 4 hoạt động").assertIsDisplayed().performClick()
        assertEquals(previous, selected)
    }

    @Test fun practiceModeSectionOpensGroupedBottomSheetAndGuestBadges() {
        var matches by mutableIntStateOf(0)
        var listens by mutableIntStateOf(0)
        var chats by mutableIntStateOf(0)
        var survivals by mutableIntStateOf(0)
        var requiresSignIn by mutableStateOf(false)
        val densityDp = compose.density.density

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.padding(16.dp)) {
                        PracticeModeSection(
                            onMatch = { matches++ },
                            onListen = { listens++ },
                            onChat = { chats++ },
                            onSurvival = { survivals++ },
                            requiresSignInForConnected = requiresSignIn,
                        )
                    }
                }
            }
        }

        val trigger = compose.onNodeWithTag("home_choose_practice")
        trigger.assertIsDisplayed()
        assertTrue("Choose practice button height >= 48dp", trigger.fetchSemanticsNode().boundsInRoot.height >= 47.5f * densityDp)
        compose.onNodeWithText("Đổi cách luyện tập").assertDoesNotExist()
        compose.onNodeWithText("Thực hành thêm").assertDoesNotExist()
        compose.onNodeWithText("Nối nghĩa").assertDoesNotExist()

        trigger.performClick()
        compose.onNodeWithTag("practice_mode_sheet").assertIsDisplayed()
        compose.onNodeWithText("Luyện tập nhanh").assertIsDisplayed()
        compose.onNodeWithText("Thực hành nâng cao").assertIsDisplayed()
        compose.onNodeWithText("Nối nghĩa").assertIsDisplayed()
        compose.onNodeWithText("Nghe điền từ").assertIsDisplayed()
        compose.onNodeWithText("Luyện hội thoại AI").assertIsDisplayed()
        compose.onNodeWithText("Sinh tồn từ vựng").assertIsDisplayed()
        compose.onNodeWithText("Sinh tồn từ vựng V4").assertDoesNotExist()
        compose.onNodeWithText("Cần đăng nhập").assertDoesNotExist()

        val closeBtn = compose.onNodeWithTag("practice_sheet_close")
        assertTrue("Close button height >= 48dp", closeBtn.fetchSemanticsNode().boundsInRoot.height >= 47.5f * densityDp)
        closeBtn.performClick()
        compose.onNodeWithTag("practice_mode_sheet").assertDoesNotExist()

        requiresSignIn = true
        trigger.performClick()
        assertEquals(2, compose.onAllNodesWithText("Cần đăng nhập").fetchSemanticsNodes().size)

        compose.onNodeWithTag("home_survival").performScrollTo().performClick()
        assertEquals(1, survivals)
        compose.onNodeWithTag("practice_mode_sheet").assertDoesNotExist()

        trigger.performClick()
        compose.onNodeWithTag("home_match").performScrollTo().performClick()
        assertEquals(1, matches)
        assertEquals(0, listens)
        assertEquals(0, chats)
    }

    @Test fun dynamicTodayHierarchyPutsSinglePrimaryCtaAndCompactsUnavailableRecommendation() {
        val sampleSession = RecommendedSession(
            id = "rec-dyn",
            title = "Du lịch hằng ngày",
            topicId = "travel",
            topicLabel = "Du lịch",
            level = CefrLevel.A2,
            releaseId = "r1",
            items = listOf(
                RecommendedWordItem(
                    wordId = "w1",
                    wordVersion = 1,
                    releaseId = "r1",
                    spelling = "itinerary",
                    meaningId = "m1",
                    partOfSpeech = "noun",
                    meaningText = "lịch trình",
                    level = CefrLevel.A2,
                    isChallenge = true,
                ),
            ),
            generatedAtMillis = 1000L,
            effectiveLevel = CefrLevel.A2,
        )
        var due by mutableIntStateOf(5)
        var recState by mutableStateOf(RecommendedSessionUiState(session = sampleSession))
        val densityDp = compose.density.density

        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                    TodayPrioritizedActions(
                        due = due,
                        learned = 12,
                        exploreLabel = "Chủ đề",
                        onReview = {},
                        onExplore = {},
                        hasRecommendedSession = recState.session != null,
                        recommendedSlot = { hasDue, compactUnavailable ->
                            RecommendedSessionCard(
                                uiState = recState,
                                onStartNow = {},
                                onRefresh = {},
                                hasDueReviews = hasDue,
                                compactUnavailable = compactUnavailable,
                            )
                        },
                        practiceSlot = {
                            PracticeModeSection(onMatch = {}, onListen = {}, onChat = null, onSurvival = null)
                        },
                    )
                }
            }
        }

        // Case 1: due > 0 -> ReviewAction is primary above compact "Gợi ý thêm"
        val reviewTop = compose.onNodeWithTag("home_next_action").fetchSemanticsNode().boundsInRoot.top
        val recStudyNode = compose.onNodeWithTag("recommended_study_now").fetchSemanticsNode()
        assertTrue("Recommended button height >= 48dp", recStudyNode.boundsInRoot.height >= 47.5f * densityDp)
        compose.onNodeWithText("Gợi ý thêm").assertIsDisplayed()
        assertTrue("Review CTA appears above secondary recommendation when due > 0", reviewTop < recStudyNode.boundsInRoot.top)

        // Case 2: due == 0 & hasSession -> Recommendation is primary above compact ReviewAction
        due = 0
        compose.onNodeWithText("Gợi ý hôm nay").assertIsDisplayed()
        val recPrimaryTop = compose.onNodeWithTag("recommended_study_now").fetchSemanticsNode().boundsInRoot.top
        val compactExploreNode = compose.onNodeWithTag("home_next_action").fetchSemanticsNode()
        assertTrue("Compact explore CTA height >= 48dp", compactExploreNode.boundsInRoot.height >= 47.5f * densityDp)
        assertTrue("Primary recommendation appears above compact review when due == 0", recPrimaryTop < compactExploreNode.boundsInRoot.top)

        // Case 3: due == 0 & error -> ReviewAction is primary above PracticeModeSection above compact retry strip
        recState = RecommendedSessionUiState(error = "Mất kết nối.")
        val exploreTop = compose.onNodeWithTag("home_next_action").fetchSemanticsNode().boundsInRoot.top
        val practiceTop = compose.onNodeWithTag("home_choose_practice").fetchSemanticsNode().boundsInRoot.top
        val retryNode = compose.onNodeWithTag("recommended_refresh").fetchSemanticsNode()
        assertTrue("Retry button height >= 48dp", retryNode.boundsInRoot.height >= 47.5f * densityDp)
        assertTrue("Explore CTA above practice card", exploreTop < practiceTop)
        assertTrue("Practice card above compact error strip", practiceTop < retryNode.boundsInRoot.top)
    }
}
