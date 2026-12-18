package com.fallen.domain.port

import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession

internal interface LearningTopicsRepository {
    suspend fun listTopics(
        interestTopicIds: List<String> = emptyList(),
        useLearningProgress: Boolean = false,
    ): List<InterestTopic>

    /** Topics already on the device (the last server list, else the offline pack), shown while [listTopics] waits. */
    suspend fun localTopics(): List<InterestTopic> = emptyList()
}

internal interface RecommendationRepository {
    suspend fun fetchSession(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot = AdaptiveFeedbackSnapshot(),
    ): RecommendedSession

    suspend fun fetchAlternative(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
        excluded: Set<String>,
    ): RecommendedSession = fetchSession(owner, profile, feedback)
}

internal interface RecommendedSessionCache {
    fun read(owner: String): RecommendedSession?
    fun save(owner: String, session: RecommendedSession)
    fun clear(owner: String)
}
