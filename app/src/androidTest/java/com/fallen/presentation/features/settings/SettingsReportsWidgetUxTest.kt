package com.fallen.presentation.features.settings

import android.graphics.Color
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.R
import com.fallen.domain.model.Appearance
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.model.Report
import com.fallen.domain.model.ReportCategory
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.platform.widget.StudyWidget
import com.fallen.platform.widget.toWidgetWord
import com.fallen.platform.widget.widgetPalette
import com.fallen.presentation.features.reports.ReportHistoryContent
import com.fallen.presentation.features.reports.ReportSheetContent
import com.fallen.presentation.features.settings.SettingsScreen
import com.fallen.presentation.features.settings.SettingsTimePickerDialog
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsReportsWidgetUxTest {
    @get:Rule val compose = createComposeRule()

    private val noopSpeech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    @Test
    fun settingsScreenUsesNavRowsAndMaterial3TimePickerInDarkLargeFont() {
        var prefs by mutableStateOf(StudyPreferences(appearance = Appearance.DARK, reminderMinutes = 20 * 60 + 15))
        var editInterestsClicks by mutableIntStateOf(0)
        var editLevelClicks by mutableIntStateOf(0)
        var showPicker by mutableStateOf(true)
        var confirmedHour by mutableIntStateOf(-1)
        var confirmedMinute by mutableIntStateOf(-1)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        SettingsScreen(
                            prefs = prefs,
                            update = { prefs = it(prefs) },
                            owner = null,
                            speech = noopSpeech,
                            onEditInterests = { editInterestsClicks++ },
                            onEditLevel = { editLevelClicks++ },
                            onBack = {},
                        )
                    }
                    if (showPicker) {
                        SettingsTimePickerDialog(
                            initialHour = 20,
                            initialMinute = 15,
                            onDismiss = { showPicker = false },
                            onConfirm = { h, m ->
                                confirmedHour = h
                                confirmedMinute = m
                                showPicker = false
                            },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Chọn giờ nhắc").assertIsDisplayed()
        compose.onNodeWithTag("settings_time_mode_toggle").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Đồng hồ").assertIsDisplayed()
        compose.onNodeWithTag("settings_time_confirm").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(20, confirmedHour)
        assertEquals(15, confirmedMinute)

        compose.onNodeWithTag("settings_edit_interests")
            .performScrollTo()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, editInterestsClicks)

        compose.onNodeWithTag("settings_edit_level")
            .performScrollTo()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, editLevelClicks)
    }

    @Test
    fun reportSheetProvidesEscapeHatchOnPendingCommandAndFullWidthDoneActions() {
        var description by mutableStateOf("")
        var category by mutableStateOf(ReportCategory.MEANING)
        var pendingCommand by mutableStateOf(false)
        var sent by mutableStateOf(false)
        var closeCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        ReportSheetContent(
                            title = "reservation · Du lịch",
                            category = category,
                            description = description,
                            busy = false,
                            hasPendingCommand = pendingCommand,
                            sent = sent,
                            error = if (pendingCommand) "Chưa hoàn tất thao tác báo lỗi. Hãy thử lại." else null,
                            onCategoryChange = { category = it },
                            onDescriptionChange = { description = it },
                            onRetryLoad = {},
                            onSubmit = { pendingCommand = true },
                            onHistory = {},
                            onClose = { closeCalls++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("report_description_input").performScrollTo().performTextInput("Thiếu ví dụ.")
        compose.onNodeWithText("12 / 1000 ký tự").performScrollTo().assertIsDisplayed()
        savePreview("report", compose.onRoot().captureToImage().asAndroidBitmap())
        compose.onNodeWithTag("report_submit_button").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()

        compose.onNodeWithText("Chưa xác nhận được kết quả gửi").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("report_escape_close").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, closeCalls)

        pendingCommand = false
        sent = true
        compose.onNodeWithText("Đã gửi báo lỗi").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("report_close_button").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(2, closeCalls)
    }

    @Test
    fun reportHistoryUsesLazyListSemanticPillsAndStructuredDetailInDarkLargeFont() {
        val sampleReports = listOf(
            Report("r1", ReportCategory.MEANING, "reservation · Du lịch", "Nghĩa cần rõ hơn.", "RESOLVED", "2026-12-08T01:00:00Z", "Đã cập nhật nghĩa mới."),
            Report("r2", ReportCategory.PRONUNCIATION, "itinerary · Du lịch", "Giọng hơi nhanh.", "REJECTED", "2026-12-07T01:00:00Z", null),
            Report("r3", ReportCategory.OTHER, "receipt · Mua sắm", "Ghi chú thêm.", "IN_REVIEW", "2026-12-06T01:00:00Z", null),
        )
        var reports by mutableStateOf<List<Report>?>(emptyList())
        var selectedId by mutableStateOf<String?>(null)
        var error by mutableStateOf<String?>("Chưa hoàn tất thao tác báo lỗi. Hãy thử lại.")
        var retryCalls by mutableIntStateOf(0)
        var loadMoreCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        ReportHistoryContent(
                            reports = reports,
                            selectedId = selectedId,
                            detail = sampleReports.firstOrNull { it.id == selectedId },
                            hasMore = true,
                            busy = false,
                            error = error,
                            onBack = { selectedId = null },
                            onRetry = { retryCalls++ },
                            onSelectReport = { selectedId = it },
                            onLoadMore = { loadMoreCalls++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Thử lại").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retryCalls)

        error = null
        compose.onNodeWithText("Chưa có báo lỗi").assertIsDisplayed()

        reports = sampleReports
        compose.onNodeWithTag("report_history_list").assertIsDisplayed()
        compose.onNodeWithText("Đã xử lý").assertIsDisplayed()
        compose.onNodeWithTag("report_history_list").performScrollToNode(hasTestTag("report_load_more"))
        compose.onNodeWithTag("report_load_more").assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, loadMoreCalls)

        compose.onNodeWithTag("report_history_list").performScrollToNode(hasTestTag("report_item_r1"))
        compose.onNodeWithTag("report_item_r1").performClick()
        compose.onNodeWithText("Chi tiết báo lỗi").assertIsDisplayed()
        compose.onNodeWithText("Kết luận").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đã cập nhật nghĩa mới.").performScrollTo().assertIsDisplayed()
    }

    private fun savePreview(name: String, bitmap: android.graphics.Bitmap) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun studyWidgetInflatesAllThreeSizesWithFallenThemeColorsAndReadableFonts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val word = Word(
            id = "reservation",
            version = 1,
            spelling = "internationalization",
            meanings = listOf(
                Meaning(
                    id = "m1",
                    partOfSpeech = "noun",
                    text = "quốc tế hóa",
                    examples = listOf(MeaningExample("Support internationalization.", "Hỗ trợ quốc tế hóa.")),
                ),
            ),
        ).toWidgetWord()

        assertEquals("Danh từ · quốc tế hóa", word.firstMeaning)

        val lightPalette = widgetPalette(dark = false)
        val darkPalette = widgetPalette(dark = true)
        assertEquals(Color.rgb(48, 75, 196), lightPalette.accent)
        assertEquals(Color.rgb(167, 185, 255), darkPalette.accent)

        val minFontPx = 12f * context.resources.displayMetrics.scaledDensity - 0.5f
        val layouts = listOf(
            R.layout.study_widget to 220,
            R.layout.study_widget_compact to 100,
            R.layout.study_widget_tiny to 60,
        )

        for (dark in listOf(false, true)) {
            val expectedPalette = widgetPalette(dark)
            for ((layout, height) in layouts) {
                val remoteViews = StudyWidget.buildWidgetViews(
                    context = context,
                    dark = dark,
                    owner = "demo",
                    status = "Xem từ ↗",
                    word = word,
                    layout = layout,
                    height = height,
                    dueCount = if (dark) 3 else 0,
                )
                val host = FrameLayout(context)
                if (layout != R.layout.study_widget_tiny) {
                    val suggestion = StudyWidget.buildWidgetViews(
                        context, dark, "demo", "Xem từ ↗", word, layout, height, dueCount = 3, suggested = true,
                    ).apply(context, host)
                    assertEquals("Gợi ý cho bạn", suggestion.findViewById<TextView>(R.id.widget_label).text.toString())
                }
                val view = remoteViews.apply(context, host)
                if (layout == R.layout.study_widget) {
                    val density = context.resources.displayMetrics.density
                    val w = (320 * density).toInt()
                    val h = (height * density).toInt()
                    view.measure(
                        android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
                    )
                    view.layout(0, 0, w, h)
                    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                    view.draw(android.graphics.Canvas(bitmap))
                    savePreview(if (dark) "widget-dark" else "widget-light", bitmap)
                }
                val wordView = view.findViewById<TextView>(R.id.widget_word)
                assertEquals("internationalization", wordView.text.toString())
                assertEquals(TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM, wordView.autoSizeTextType)
                assertEquals(expectedPalette.foreground, wordView.currentTextColor)

                val titleView = view.findViewById<TextView>(R.id.widget_title)
                assertEquals(expectedPalette.accent, titleView.currentTextColor)
                assertTrue("widget_title must be >= 12sp", titleView.textSize >= minFontPx)

                if (layout != R.layout.study_widget_tiny) {
                    val label = view.findViewById<TextView>(R.id.widget_label)
                    assertEquals(if (dark) "3 từ đến hạn" else "Từ đã lưu", label.text.toString())
                    val meaningView = view.findViewById<TextView>(R.id.widget_meaning)
                    assertEquals("Danh từ · quốc tế hóa", meaningView.text.toString())
                    assertTrue("widget_meaning must be >= 12sp", meaningView.textSize >= minFontPx)
                }
            }
        }
    }
}
