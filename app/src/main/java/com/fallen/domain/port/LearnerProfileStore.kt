package com.fallen.domain.port

import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.PlacementTestPack

internal interface LearnerProfileStore {
    fun read(owner: String): LearnerProfile
    fun save(owner: String, profile: LearnerProfile)
    fun clear(owner: String)
}

internal interface PlacementRepository {
    fun loadTest(): PlacementTestPack
    suspend fun syncProfile(owner: String, profile: LearnerProfile) = Unit
}
