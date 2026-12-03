package com.fallen.domain.port

import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession

internal interface RecommendationRepository {
    suspend fun fetchSession(owner: String, profile: LearnerProfile): RecommendedSession
}

internal interface RecommendedSessionCache {
    fun read(owner: String): RecommendedSession?
    fun save(owner: String, session: RecommendedSession)
    fun clear(owner: String)
}
