package com.fallen.domain.model

internal data class LearningTopic(val id: String, val title: String)
internal data class TopicLesson(
    val releaseId: String,
    val level: String,
    val words: List<Word>,
    val learnedMeaningIds: Set<String> = emptySet(),
    val total: Int = words.size,
    val reviewOnly: Boolean = false,
)

internal val Word.topicMeaningId: String get() = meanings.single().id
