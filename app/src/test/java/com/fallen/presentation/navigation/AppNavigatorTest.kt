package com.fallen.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigatorTest {
    @Test fun todayIsTheRootAndBackThereBelongsToTheSystem() {
        val navigator = AppNavigator()
        assertEquals(Route.Today, navigator.current)
        assertNull(navigator.previous)
        assertFalse(navigator.canGoBack)
        assertFalse(navigator.back())
        assertEquals(listOf(Route.Today), navigator.routes)
    }

    @Test fun startingElsewhereKeepsTodayBelow() {
        val navigator = AppNavigator(Route.Search)
        assertEquals(listOf(Route.Today, Route.Search), navigator.routes)
        assertTrue(navigator.back())
        assertEquals(Route.Today, navigator.current)
    }

    @Test fun pushAddsScreensAndBackReturnsInOrder() {
        val navigator = AppNavigator()
        navigator.switchTo(Route.Saved)
        navigator.push(Route.Due)
        navigator.push(Route.Detail)
        assertEquals(Route.Due, navigator.previous)
        assertTrue(navigator.back())
        assertEquals(Route.Due, navigator.current)
        assertTrue(navigator.back())
        assertEquals(Route.Saved, navigator.current)
    }

    @Test fun pushingTheScreenOnTopDoesNothing() {
        val navigator = AppNavigator()
        navigator.push(Route.Detail)
        navigator.push(Route.Detail)
        assertEquals(listOf(Route.Today, Route.Detail), navigator.routes)
    }

    @Test fun switchingTabsDropsEverythingAboveToday() {
        val navigator = AppNavigator()
        navigator.switchTo(Route.Decks)
        navigator.push(Route.Deck)
        navigator.push(Route.Study)
        navigator.switchTo(Route.Search)
        assertEquals(listOf(Route.Today, Route.Search), navigator.routes)
        navigator.switchTo(Route.Today)
        assertEquals(listOf(Route.Today), navigator.routes)
    }

    @Test fun popToReturnsToAScreenFurtherDown() {
        val survival = Route.Connected(ConnectedFeature.SURVIVAL_V4)
        val navigator = AppNavigator()
        navigator.push(survival)
        navigator.push(Route.Search)
        navigator.push(Route.Detail)
        assertTrue(survival in navigator)
        assertTrue(navigator.popTo(survival))
        assertEquals(listOf(Route.Today, survival), navigator.routes)
        assertFalse(navigator.popTo(Route.Saved))
        assertEquals(survival, navigator.current)
    }

    @Test fun routesWithArgumentsAreComparedByValue() {
        val navigator = AppNavigator()
        navigator.switchTo(Route.Topics)
        navigator.push(Route.Topic("food", "Đồ ăn"))
        navigator.push(Route.Topic("food", "Đồ ăn"))
        assertEquals(3, navigator.routes.size)
        assertEquals("topic:food", navigator.current.key)
        assertEquals("connected:GAMES", Route.Connected(ConnectedFeature.GAMES).key)
    }
}
