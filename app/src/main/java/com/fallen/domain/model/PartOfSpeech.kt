package com.fallen.domain.model

import java.util.Locale

/** The Vietnamese name of a part of speech; slash-separated values are labelled one by one. */
internal fun partOfSpeechLabel(value: String): String = if ('/' in value) {
    value.split('/').map(::partOfSpeechLabel).filter(String::isNotBlank).distinct().joinToString(" / ")
} else when (value.trim().lowercase(Locale.ROOT)) {
    "noun", "n", "n." -> "Danh từ"
    "verb", "v", "v." -> "Động từ"
    "adjective", "adj", "adj." -> "Tính từ"
    "adverb", "adv", "adv." -> "Trạng từ"
    "pronoun", "pron", "pron." -> "Đại từ"
    "preposition", "prep", "prep." -> "Giới từ"
    "conjunction", "conj", "conj." -> "Liên từ"
    "interjection", "interj", "interj." -> "Thán từ"
    "determiner", "det", "det." -> "Từ hạn định"
    "phrasal verb" -> "Cụm động từ"
    "auxiliary verb" -> "Trợ động từ"
    "modal verb" -> "Động từ tình thái"
    "phrase" -> "Cụm từ"
    "abbreviation" -> "Từ viết tắt"
    "idiom" -> "Thành ngữ"
    "article" -> "Mạo từ"
    "numeral" -> "Số từ"
    "verb form" -> "Dạng động từ"
    "verb phrase" -> "Cụm động từ"
    "noun phrase" -> "Cụm danh từ"
    "prefix" -> "Tiền tố"
    "suffix" -> "Hậu tố"
    "other" -> ""
    else -> value
}
