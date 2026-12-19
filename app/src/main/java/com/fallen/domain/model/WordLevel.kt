package com.fallen.domain.model

/**
 * CEFR level of a word's meaning, shown on flashcards. Covers the whole scale, unlike
 * [TopicLevel] and [CefrLevel], which only hold the levels the app can teach and place.
 */
enum class WordLevel {
    A1, A2, B1, B2, C1, C2;

    companion object {
        fun parse(value: String?): WordLevel? = entries.firstOrNull { it.name == value }
    }
}
