package com.fallen.domain.model

data class RecommendedWordItem(
    val wordId: String,
    val wordVersion: Int,
    val releaseId: String,
    val spelling: String,
    val phonetic: String = "",
    val meaningId: String,
    val partOfSpeech: String,
    val meaningText: String,
    val example: String = "",
    val translation: String = "",
    val image: String? = null,
    val level: CefrLevel,
    val isChallenge: Boolean = false,
    val topicId: String? = null,
) {
    /** Builds a Word pinned strictly to the single recommended Meaning and optional image. */
    fun toWord(): Word = Word(
        id = wordId,
        version = wordVersion,
        spelling = spelling,
        phonetic = phonetic,
        meanings = listOf(
            Meaning(
                id = meaningId,
                partOfSpeech = partOfSpeech,
                text = meaningText,
                example = example,
                translation = translation,
                image = image,
            ),
        ),
        releaseId = releaseId,
        image = image,
        speechText = spelling,
    )
}

data class RecommendedSession(
    val id: String,
    val title: String,
    val topicId: String,
    val topicLabel: String,
    val level: CefrLevel,
    val releaseId: String,
    val items: List<RecommendedWordItem>,
    val generatedAtMillis: Long,
    val effectiveLevel: CefrLevel = level,
    val adaptationSummary: AdaptationSummary? = null,
) {
    val wordCount: Int get() = items.size
    fun toWords(): List<Word> = items.map(RecommendedWordItem::toWord)
}

internal enum class RecommendedSessionSource { LIVE, CACHED }
