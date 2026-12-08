package com.fallen.platform.widget

import com.fallen.domain.model.Word
import com.fallen.presentation.components.partOfSpeechLabel

internal data class WidgetMeaning(val part: String, val text: String) {
    fun display(): String = listOf(part, text).filter(String::isNotBlank).joinToString(" · ")
}

internal data class WidgetWord(
    val id: String,
    val word: String,
    val meanings: List<WidgetMeaning>,
    val example: String = "",
    val translation: String = "",
) {
    val firstMeaning: String get() = meanings.firstOrNull()?.display().orEmpty()

    fun additionalContent(): Pair<String, String>? {
        val more = meanings.drop(1).map { it.display() }.filter(String::isNotBlank)
        if (more.isNotEmpty()) return "NGHĨA KHÁC" to more.joinToString("\n")
        if (example.isNotBlank()) return "VÍ DỤ" to listOf(example, translation).filter(String::isNotBlank).joinToString("\n")
        return null
    }
}

internal fun Word.toWidgetWord(): WidgetWord {
    val usable = meanings.filter { it.text.isNotBlank() }
    val first = usable.firstOrNull()
    val example = first?.examples?.firstOrNull { it.text.isNotBlank() }
    return WidgetWord(
        id = id,
        word = spelling,
        meanings = usable.map { WidgetMeaning(partOfSpeechLabel(it.partOfSpeech), it.text) },
        example = example?.text ?: first?.example.orEmpty(),
        translation = example?.translation ?: first?.translation.orEmpty(),
    )
}
