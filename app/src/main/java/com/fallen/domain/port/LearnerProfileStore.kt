package com.fallen.domain.port

import com.fallen.domain.model.LearnerProfile

internal interface LearnerProfileStore {
    fun read(owner: String): LearnerProfile
    fun save(owner: String, profile: LearnerProfile)
    fun clear(owner: String)
}
