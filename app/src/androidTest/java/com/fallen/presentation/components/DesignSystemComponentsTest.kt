package com.fallen.presentation.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.DestructiveButton
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenSearchField
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.RatingButton
import com.fallen.presentation.components.SettingsNavRow
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.WordRow
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DesignSystemComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sharedAtomsAndMoleculesMeetTouchAndScalingContractsInDarkMode() {
        var query by mutableStateOf("")
        var loadingAction by mutableStateOf(false)
        var actionClicks by mutableIntStateOf(0)
        var emptyActionClicks by mutableIntStateOf(0)
        var navClicks by mutableIntStateOf(0)
        var backClicks by mutableIntStateOf(0)
        val densityDp = compose.density.density

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Header("Sở thích học tập", back = { backClicks++ }, subtitle = "Bước 1/2", compact = true)
                        FallenSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Nhập từ cần tra",
                            label = "Tìm kiếm",
                            inputTag = "ds_search_input",
                            clearTag = "ds_search_clear",
                        )
                        StatusBanner(
                            message = "Không thể kết nối máy chủ.",
                            tone = StatusTone.ERROR,
                            title = "Lỗi đồng bộ",
                            actionLabel = "Thử lại ngay",
                            onAction = { actionClicks++ },
                        )
                        StatusPill("Đã hoàn tất", tone = StatusTone.SUCCESS, icon = AppIcon.Check)
                        ActionButton("Lưu thay đổi", loading = loadingAction) { actionClicks++ }
                        DestructiveButton("Xóa vĩnh viễn") { actionClicks++ }
                        OutlineButton("Hủy bỏ") { actionClicks++ }
                        RatingButton("Chưa nhớ", enabled = true, remembered = false) { actionClicks++ }
                        RatingButton("Đã nhớ", enabled = true, remembered = true) { actionClicks++ }
                        FallenCard {
                            SettingsNavRow(
                                title = "Trình độ & Xếp lớp",
                                subtitle = "Cập nhật trình độ CEFR",
                                value = "A2",
                                icon = AppIcon.Stats,
                                onClick = { navClicks++ },
                            )
                            WordRow(
                                word = Word("w1", 1, "journey", meanings = listOf(Meaning("m1", "noun", "hành trình"))),
                                detail = "hành trình",
                                onClick = { navClicks++ },
                                showDivider = false,
                            )
                        }
                        EmptyState(
                            title = "Chưa có dữ liệu",
                            subtitle = "Hãy thêm từ mới để bắt đầu.",
                            icon = AppIcon.Bookmark,
                            actionLabel = "Khám phá ngay",
                            onAction = { emptyActionClicks++ },
                        )
                    }
                }
            }
        }

        val backBounds = compose.onNodeWithContentDescription("Quay lại").fetchSemanticsNode().boundsInRoot
        assertTrue("Back button width >= 48dp", backBounds.width >= 47.5f * densityDp)
        assertTrue("Back button height >= 48dp", backBounds.height >= 47.5f * densityDp)
        compose.onNodeWithContentDescription("Quay lại").performClick()
        assertEquals(1, backClicks)

        compose.onNodeWithText("Bước 1/2").assertIsDisplayed()
        compose.onNodeWithText("Sở thích học tập").assertIsDisplayed()

        compose.onNodeWithTag("ds_search_input").performTextInput("coffee")
        val clearNode = compose.onNodeWithTag("ds_search_clear")
        val clearBounds = clearNode.fetchSemanticsNode().boundsInRoot
        assertTrue("Clear button height >= 48dp", clearBounds.height >= 47.5f * densityDp)
        clearNode.performClick()
        assertEquals("", query)

        compose.onNodeWithText("Lưu thay đổi").assertIsEnabled().performClick()
        assertEquals(1, actionClicks)
        loadingAction = true
        compose.onNodeWithText("Lưu thay đổi").assertIsNotEnabled()

        compose.onNodeWithText("Trình độ & Xếp lớp").performScrollTo().performClick()
        assertEquals(1, navClicks)

        compose.onNodeWithText("Khám phá ngay").performScrollTo().performClick()
        assertEquals(1, emptyActionClicks)
    }
}
