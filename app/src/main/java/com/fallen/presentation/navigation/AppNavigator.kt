package com.fallen.presentation.navigation

import androidx.compose.runtime.mutableStateListOf

/**
 * The learning app's back stack. Today is always at the bottom, so Back from any tab returns there
 * and Back on Today leaves the app.
 *
 * It lives as long as the learner's view models, like the data the screens show; neither survives
 * the process being killed.
 */
internal class AppNavigator(start: Route = Route.Today) {
    private val stack = mutableStateListOf<Route>(Route.Today).apply { if (start != Route.Today) add(start) }

    val current: Route get() = stack.last()
    val previous: Route? get() = stack.getOrNull(stack.lastIndex - 1)
    val canGoBack: Boolean get() = stack.size > 1
    val routes: List<Route> get() = stack.toList()

    operator fun contains(route: Route) = route in stack

    /** Opens a tab of the dock: its stack is Today and the tab. */
    fun switchTo(tab: Route) {
        stack.removeRange(1, stack.size)
        if (tab != Route.Today) stack.add(tab)
    }

    /** Opens [route] on top; opening the screen already shown does nothing. */
    fun push(route: Route) {
        if (current != route) stack.add(route)
    }

    /** Closes the current screen; false on Today, where Back belongs to the system. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Returns to [route] if it is on the stack, closing everything above it. */
    fun popTo(route: Route): Boolean {
        val index = stack.lastIndexOf(route)
        if (index < 0) return false
        stack.removeRange(index + 1, stack.size)
        return true
    }
}
