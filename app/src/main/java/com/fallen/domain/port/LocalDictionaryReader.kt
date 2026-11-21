package com.fallen.domain.port

/** A bundled lexical entry has no Firebase word identity or version. */
enum class DictionaryDirection { ENGLISH_VIETNAMESE, VIETNAMESE_ENGLISH }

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

interface LocalDictionaryReader {
    suspend fun search(query: String, limit: Int = 20): List<LocalDictionaryEntry>
    suspend fun entry(direction: DictionaryDirection, headword: String): LocalDictionaryEntry?
}
