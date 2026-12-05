package com.fallen.domain.port

import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.PlacementScorer
import com.fallen.domain.model.PlacementTestPack

internal interface LearnerProfileStore {
    fun read(owner: String): LearnerProfile
    fun save(owner: String, profile: LearnerProfile)
    fun clear(owner: String)
}

internal interface PlacementRepository {
    fun loadTest(): PlacementTestPack
    suspend fun fetchTest(): PlacementTestPack = loadTest()
    suspend fun gradeTest(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult =
        PlacementScorer.grade(pack, answers)
    suspend fun saveSelfSelectedLevel(owner: String, level: CefrLevel) = Unit
    suspend fun saveEstimatedLevel(owner: String, pack: PlacementTestPack, answers: Map<String, Int>) = Unit
    suspend fun fetchSavedLevel(owner: String): Pair<CefrLevel, LevelSource>? = null
    suspend fun syncProfile(owner: String, profile: LearnerProfile) = Unit
}
