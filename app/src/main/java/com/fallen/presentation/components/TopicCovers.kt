package com.fallen.presentation.components

private val coveredTopics = setOf(
    "food", "home", "people", "money", "travel", "health", "nature", "leisure", "numbers", "colors",
    "technology", "science", "culture", "military", "daily", "camping", "work",
)

/** The bundled cover photo of a topic, or null so the caller shows its own placeholder. Credits: assets/licenses. */
internal fun topicCover(id: String): String? = "topic-$id.jpg".takeIf { id in coveredTopics }
