package com.fallen.presentation.features.dictionary

import android.text.Html
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.port.LocalDictionaryEntry

internal data class DictionaryExample(val text: String, val translation: String = "")
internal data class DictionarySense(
    val label: String,
    val text: String,
    val examples: List<DictionaryExample> = emptyList(),
)
internal data class DictionarySupplement(val title: String, val text: String)
internal data class DictionaryRelatedGroup(val label: String, val text: String)
internal data class LocalEntryPresentation(
    val phonetic: String,
    val senses: List<DictionarySense>,
    val supplements: List<DictionarySupplement>,
    val related: Map<ConnectionType, List<DictionaryRelatedGroup>>,
)

private val entrySection = Regex("<section\\b([^>]*)>([\\s\\S]*?)</section>", RegexOption.IGNORE_CASE)
private val sectionIndex = Regex("""\bdata-section-index\s*=\s*["'](\d+)["']""", RegexOption.IGNORE_CASE)
private val thesaurusHeading = Regex("""<div\b[^>]*class\s*=\s*["']w["'][^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE)
private val familyHeading = Regex("<h4\\b[^>]*>([\\s\\S]*?)</h4>", RegexOption.IGNORE_CASE)
private val antonymPrefix = Regex("""^\s*[•·]?\s*(?:từ trái nghĩa|antonyms?)\s*:\s*""", RegexOption.IGNORE_CASE)

/** KALA section indices identify the thesaurus and word forms even when earlier sections are absent. */
internal fun presentLocalEntry(entry: LocalDictionaryEntry): LocalEntryPresentation {
    val sections = entrySection.findAll(entry.entryHtml).map {
        sectionIndex.find(it.groupValues[1])?.groupValues?.get(1)?.toIntOrNull() to it.groupValues[2]
    }.toList().ifEmpty { listOf(null to entry.entryHtml) }
    val senses = mutableListOf<DictionarySense>()
    val supplements = mutableListOf<DictionarySupplement>()
    val related = mutableMapOf<ConnectionType, MutableList<DictionaryRelatedGroup>>()
    fun addRelated(type: ConnectionType, label: String, text: String) {
        if (text.isNotBlank()) related.getOrPut(type) { mutableListOf() }.add(DictionaryRelatedGroup(label, text))
    }
    for ((index, section) in sections) {
        when (index) {
            3 -> {
                dictionaryGroups(section, thesaurusHeading).forEach { (label, text) ->
                    val (antonyms, synonyms) = text.lines().partition { antonymPrefix.containsMatchIn(it) }
                    addRelated(ConnectionType.SYNONYM, label, synonyms.joinToString("\n"))
                    addRelated(ConnectionType.ANTONYM, label, antonyms.joinToString("\n") { it.replaceFirst(antonymPrefix, "") })
                }
                continue
            }
            4 -> {
                dictionaryGroups(section, familyHeading).forEach { (label, text) ->
                    when (label.lowercase()) {
                        "family word", "changing", "derivation" -> addRelated(ConnectionType.WORD_FAMILY, "", text)
                        "collocation", "collocations" -> addRelated(ConnectionType.COLLOCATION, "", text)
                        else -> supplements += DictionarySupplement(
                            when (label.lowercase()) {
                                "tense" -> "Dạng động từ"
                                "plural" -> "Dạng số nhiều"
                                "compare" -> "Dạng so sánh"
                                else -> label.ifBlank { "Dạng từ và biến thể" }
                            },
                            text,
                        )
                    }
                }
                continue
            }
        }
        var label = ""
        var text = ""
        val examples = mutableListOf<DictionaryExample>()
        var recognized = false
        fun flush() {
            if (text.isNotBlank()) senses += DictionarySense(label, text, examples.toList())
            text = ""
            examples.clear()
        }
        // These leaf divs may contain spans/links, but never nested divs in the source schema.
        Regex("<div\\b[^>]*class\\s*=\\s*[\"']([^\"']*)[\"'][^>]*>((?:[^<]++|<(?!/?div\\b))*+)</div>", RegexOption.IGNORE_CASE)
            .findAll(section)
            .forEach { match ->
                val classes = match.groupValues[1].split(Regex("\\s+"))
                val kind = classes.firstOrNull { it in setOf("ub", "b", "m", "e", "em") } ?: return@forEach
                val value = dictionaryPlainText(match.groupValues[2])
                if (value.isBlank()) return@forEach
                when (kind) {
                    "ub", "b" -> { flush(); label = value }
                    "m" -> { flush(); text = value; recognized = true }
                    "e" -> if (text.isNotBlank()) examples += DictionaryExample(value)
                    "em" -> if (examples.isNotEmpty()) {
                        val last = examples.last()
                        examples[examples.lastIndex] = last.copy(translation = listOf(last.translation, value).filter(String::isNotBlank).joinToString("\n"))
                    }
                }
            }
        flush()
        if (!recognized) {
            val plain = dictionaryPlainText(section)
            if (plain.isNotBlank()) supplements += DictionarySupplement(
                if (index == 1) "Định nghĩa tiếng Anh" else "Nội dung từ điển", plain,
            )
        }
    }
    if (senses.isEmpty()) {
        val fallback = entry.shortMeaning.substringBefore('#').trim()
        if (fallback.isNotBlank()) senses += DictionarySense("", fallback)
        if (supplements.isEmpty()) {
            val plain = entry.entryText.replace("\\n", "\n").trim()
            if (plain.isNotBlank() && plain != fallback) supplements += DictionarySupplement("Nội dung từ điển", plain)
        }
    }
    return LocalEntryPresentation(entry.phonetic.substringBefore('#').trim(), senses, supplements, related)
}

private fun dictionaryGroups(html: String, headingPattern: Regex): List<DictionaryRelatedGroup> {
    val headings = headingPattern.findAll(html).toList()
    val groups = mutableListOf<DictionaryRelatedGroup>()
    val beforeHeading = dictionaryPlainText(html.substring(0, headings.firstOrNull()?.range?.first ?: html.length))
    if (beforeHeading.isNotBlank()) groups += DictionaryRelatedGroup("", beforeHeading)
    headings.forEachIndexed { index, heading ->
        val end = headings.getOrNull(index + 1)?.range?.first ?: html.length
        val text = dictionaryPlainText(html.substring(heading.range.last + 1, end))
        if (text.isNotBlank()) groups += DictionaryRelatedGroup(dictionaryPlainText(heading.groupValues[1]), text)
    }
    return groups
}

private fun dictionaryPlainText(html: String): String = Html.fromHtml(
    html.replace("\\n", "\n").replace(Regex("</div>|<br\\s*/?>|</p>|</h[1-6]>", RegexOption.IGNORE_CASE), "<br>"),
    Html.FROM_HTML_MODE_COMPACT,
).toString().lines().map { it.replace(Regex("[\\t \\u00a0]+"), " ").trim() }
    .filter(String::isNotBlank).joinToString("\n")
