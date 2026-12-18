package com.fallen.domain.port

enum class DictionaryDirection { ENGLISH_VIETNAMESE, VIETNAMESE_ENGLISH }

/** A word saved from the old bundled dictionary; it has no Firebase word identity or version. */
data class LocalDictionaryEntry(
    val direction: DictionaryDirection,
    val headword: String,
    val phonetic: String = "",
    val shortMeaning: String = "",
    val entryHtml: String = "",
    val entryText: String = "",
    val formattedWord: com.fallen.domain.model.Word? = null,
) {
    val key: String get() = "${direction.name}:$headword"
}
