package com.fallen.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.navigation.LearningDock
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LearningDockTest {
    @get:Rule val compose = createComposeRule()

    @Test fun detailDockSelectionFollowsDirectAndNestedOrigin() {
        var page by mutableStateOf(LearningPage.DETAIL)
        var origin by mutableStateOf(LearningPage.TOPIC)
        compose.setContent {
            FallenTheme {
                LearningDock(page, origin, LearningPage.TOPICS) { page = it }
            }
        }

        compose.onNodeWithTag("nav_topics").assertIsSelected()
        compose.onNodeWithTag("nav_dictionary").assertIsNotSelected()

        compose.runOnIdle { origin = LearningPage.SAVED }
        compose.onNodeWithTag("nav_vocabulary").assertIsSelected()
        compose.onNodeWithTag("nav_dictionary").assertIsNotSelected()

        // Nested detail routes retain the root origin held in previousPage.
        compose.runOnIdle { page = LearningPage.DETAIL }
        compose.onNodeWithTag("nav_vocabulary").assertIsSelected()
    }
    @Test fun changingTabsKeepsTapTargetsFixed() {
        var page by mutableStateOf(LearningPage.TODAY)
        val tabs = listOf("nav_home", "nav_decks", "nav_dictionary", "nav_vocabulary")
        compose.setContent {
            FallenTheme {
                LearningDock(page, LearningPage.SEARCH, LearningPage.DECKS) { page = it }
            }
        }
        fun bounds() = tabs.map { compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        val initial = bounds()
        tabs.forEach { selected ->
            compose.onNodeWithTag(selected).performClick().assertIsSelected()
            tabs.filter { it != selected }.forEach { compose.onNodeWithTag(it).assertIsNotSelected() }
            assertEquals(initial, bounds())
        }
    }
}
