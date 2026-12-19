package com.fallen.presentation.navigation

/** A game, opened full screen over the learning app. */
enum class PracticeFeature { GAMES, LISTEN, SURVIVAL_V4 }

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
    data class Practice(val feature: PracticeFeature) : Route

    /** Identifies the screen's saved UI state (scroll position and the like) while it is off screen. */
    val key: String get() = when (this) {
        is Topic -> "topic:$id"
        is Practice -> "practice:${feature.name}"
        else -> toString()
    }
}
