package com.fallen.domain.port

import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import kotlinx.coroutines.flow.StateFlow

/** The learner's topics and lessons. Everything is read from the device; syncing only backs it up. */
internal interface TopicRepository {
    /** Bumps whenever a topic collection changes on the device. */
    val collectionRevision: StateFlow<Int>
    suspend fun topics(): List<LearningTopic>
    /** The words collected in a topic; picks the first ones when it is new. */
    suspend fun collection(topicId: String, level: String?): TopicLesson
    /** The next words to study, leaving out [excludeMeaningIds]; empty once the topic has no more. */
    suspend fun lesson(topicId: String, level: String?, excludeMeaningIds: Set<String> = emptySet()): TopicLesson
    /** Best effort: exchanges one topic's collection with the account. */
    suspend fun syncCollection(topicId: String)
    /** Best effort: uploads every topic with unsent study, plus the active one. */
    suspend fun syncPendingTopics(activeTopicId: String?)
}
