package com.fallen.presentation.components

private val previewWhitespace = Regex("[\\t \\u00a0]+")
private val previewPhonetic = Regex("^(?:\\[[^]]+]|/[^/]+/)$")
private val previewPartOfSpeech = Regex(
    "^(?:danh từ|động từ|ngoại động từ|nội động từ|tính từ|trạng từ|phó từ|đại từ|giới từ|" +
        "liên từ|thán từ|mạo từ|từ hạn định|trợ động từ|cụm động từ|" +
        "noun|verb|adjective|adverb|pronoun|preposition|conjunction|interjection|determiner|" +
        "n|v|adj|adv)(?:\\s*\\([^)]*\\))?[:.]?$",
    RegexOption.IGNORE_CASE,
)

/** Full local entries also contain headings and examples; lists only need the first definition. */
internal fun wordPreview(spelling: String, text: String): String = text
    .replace("\\n", "\n")
    .replace("#;#", "\n")
    .lineSequence()
    .map { it.replace(previewWhitespace, " ").trim().trimEnd('#').trim() }
    .firstOrNull { line ->
        line.isNotBlank() &&
            !line.removePrefix("@").equals(spelling, ignoreCase = true) &&
            !previewPhonetic.matches(line) &&
            !previewPartOfSpeech.matches(line)
    }.orEmpty()
