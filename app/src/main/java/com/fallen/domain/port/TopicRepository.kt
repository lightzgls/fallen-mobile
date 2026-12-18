package com.fallen.domain.port

import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import kotlinx.coroutines.flow.StateFlow

/** Topic catalogue and per-topic lessons, served from the device pack when offline. */
internal interface TopicRepository {
    /** Bumps whenever a topic collection changes on the device. */
    val offlineRevision: StateFlow<Int>
    suspend fun cachedTopics(): List<LearningTopic>?
    suspend fun topics(interests: List<String>, signedIn: Boolean): List<LearningTopic>
    suspend fun cachedLesson(topicId: String): TopicLesson?
    suspend fun cachedOfflineCollection(topicId: String, level: String? = null): TopicLesson?
    suspend fun collection(topicId: String, level: String?, interests: List<String>, signedIn: Boolean): TopicLesson
    suspend fun lesson(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
        excludeMeaningIds: Set<String> = emptySet(),
        refreshPackIfEmpty: Boolean = false,
    ): TopicLesson
    /** Best effort: pulls the topic's collection and pushes local changes; failures stay queued. */
    suspend fun refreshCollection(topicId: String, signedIn: Boolean)
    /** Best effort: uploads every topic with unsent study, plus the active one. */
    suspend fun syncPendingTopics(activeTopicId: String?, signedIn: Boolean)
}
