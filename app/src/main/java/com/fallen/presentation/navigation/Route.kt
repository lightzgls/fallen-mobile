package com.fallen.presentation.navigation

/** A feature that needs the backend, opened full screen over the learning app. */
enum class ConnectedFeature { GAMES, LISTEN, CHAT, SURVIVAL_V4 }

/** A screen of the learning app. */
internal sealed interface Route {
    data object Today : Route
    data object Decks : Route
    data object Deck : Route
    data object Topics : Route
    data class Topic(val id: String, val title: String) : Route
    data object Search : Route
    data object Detail : Route
    data object Saved : Route
    data object Due : Route
    /** One study session, from its first flashcard to its result. */
    data object Study : Route
    data class Connected(val feature: ConnectedFeature) : Route

    /** Identifies the screen's saved UI state (scroll position and the like) while it is off screen. */
    val key: String get() = when (this) {
        is Topic -> "topic:$id"
        is Connected -> "connected:${feature.name}"
        else -> toString()
    }
}
