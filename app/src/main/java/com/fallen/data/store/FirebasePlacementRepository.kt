package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.PlacementScorer
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.model.PlacementThresholds
import com.fallen.domain.port.PlacementRepository
import kotlinx.coroutines.CancellationException
import java.util.UUID

internal class FirebasePlacementRepository(
    private val callable: LearningCallable,
    private val fallback: PlacementRepository = SamplePlacementRepository(),
    private val commandIdProvider: () -> String = { UUID.randomUUID().toString() },
) : PlacementRepository {
    private val receipts = CommandReceipts(callable)

    override fun loadTest(): PlacementTestPack = fallback.loadTest()

    override suspend fun fetchTest(): PlacementTestPack = try {
        val raw = callable.call("getEnglishLevelAssessment", emptyMap())
        val version = (raw["assessmentVersion"] as? String)?.takeIf(String::isNotBlank)
            ?: return fallback.loadTest()
        val rawQuestions = (raw["questions"] as? List<*>).orEmpty()
        val questions = rawQuestions.mapNotNull { entry ->
            val obj = entry.asMap()
            val id = (obj["id"] as? String)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val context = (obj["context"] as? String).orEmpty()
            val target = (obj["target"] as? String)?.takeIf(String::isNotBlank)
            val optionRows = (obj["options"] as? List<*>).orEmpty().map { it.asMap() }
            if (optionRows.isEmpty()) return@mapNotNull null
            val optionIds = optionRows.map { (it["id"] as? String).orEmpty() }
            val optionTexts = optionRows.map { (it["text"] as? String).orEmpty() }
            val targetLevel = CefrLevel.entries.firstOrNull { it.code == obj["cefrLevel"] }
                ?: CefrLevel.A1
            val skill = when (obj["skill"] as? String) {
                "VOCABULARY", "VOCABULARY_IN_CONTEXT" -> PlacementSkill.VOCABULARY_IN_CONTEXT
                "READING" -> PlacementSkill.READING
                "LISTENING" -> PlacementSkill.LISTENING
                else -> PlacementSkill.VOCABULARY_IN_CONTEXT
            }
            PlacementQuestion(
                id = id,
                skill = skill,
                prompt = context,
                options = optionTexts,
                correctIndex = -1,
                targetLevel = targetLevel,
                optionIds = optionIds,
                targetWord = target,
            )
        }
        if (questions.isEmpty()) {
            fallback.loadTest()
        } else {
            PlacementTestPack(
                version = version,
                estimatedMinutes = (raw["estimatedMinutes"] as? Number)?.toInt()?.takeIf { it > 0 } ?: 10,
                thresholds = PlacementThresholds(),
                questions = questions,
                isRemoteGraded = true,
            )
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        fallback.loadTest()
    }

    override suspend fun gradeTest(
        pack: PlacementTestPack,
        answers: Map<String, Int>,
    ): PlacementResult {
        if (!pack.isRemoteGraded) {
            return PlacementScorer.grade(pack, answers)
        }
        val answerPayload = buildAnswersPayload(pack, answers)
        val response = callable.call(
            "estimateEnglishLevel",
            mapOf(
                "assessmentVersion" to pack.version,
                "answers" to answerPayload,
            ),
        )
        val levelCode = response["cefrLevel"] as? String ?: CefrLevel.A1.code
        val level = CefrLevel.entries.firstOrNull { it.code == levelCode } ?: CefrLevel.A1
        val resolvedVersion = (response["assessmentVersion"] as? String)?.takeIf(String::isNotBlank) ?: pack.version
        val correctMap = response["correctByLevel"].asMap()
        val levelCounts = linkedMapOf<CefrLevel, Int>().apply {
            CefrLevel.entries.forEach { cefr ->
                (correctMap[cefr.code] as? Number)?.toInt()?.let { put(cefr, it) }
            }
        }
        val totalQuestions = pack.questions.size
        val totalCorrect = levelCounts.values.sum()
        val scorePercent = if (totalQuestions == 0) 0 else (totalCorrect * 100) / totalQuestions
        val prioritySkills = if (level == CefrLevel.B1) {
            emptyList()
        } else {
            listOf(PlacementSkill.VOCABULARY_IN_CONTEXT)
        }
        return PlacementResult(
            level = level,
            version = resolvedVersion,
            totalCorrect = totalCorrect,
            totalQuestions = totalQuestions,
            scorePercent = scorePercent,
            skillScores = mapOf(PlacementSkill.VOCABULARY_IN_CONTEXT to scorePercent),
            prioritySkills = prioritySkills,
            levelCorrectCounts = levelCounts,
        )
    }

    override suspend fun saveSelfSelectedLevel(owner: String, level: CefrLevel) {
        if (owner == "guest" || owner == "demo") return
        submitWithConflictRetry { expectedVersion ->
            mapOf(
                "expectedProfileVersion" to expectedVersion,
                "source" to "SELF_SELECTED",
                "cefrLevel" to level.code,
            )
        }
    }

    override suspend fun saveEstimatedLevel(
        owner: String,
        pack: PlacementTestPack,
        answers: Map<String, Int>,
    ) {
        if (owner == "guest" || owner == "demo" || !pack.isRemoteGraded) return
        val answerPayload = buildAnswersPayload(pack, answers)
        submitWithConflictRetry { expectedVersion ->
            mapOf(
                "expectedProfileVersion" to expectedVersion,
                "source" to "ESTIMATED",
                "assessmentVersion" to pack.version,
                "answers" to answerPayload,
            )
        }
    }

    override suspend fun fetchSavedLevel(owner: String): Pair<CefrLevel, LevelSource>? {
        if (owner == "guest" || owner == "demo") return null
        val profile = callable.call("getProfile", emptyMap())
        val user = profile["user"].asMap()
        val englishLevel = user["englishLevel"].asMap()
        val cefrCode = englishLevel["cefrLevel"] as? String ?: return null
        val level = CefrLevel.entries.firstOrNull { it.code == cefrCode } ?: return null
        val source = if (englishLevel["source"] == "ESTIMATED") {
            LevelSource.PLACEMENT_TEST
        } else {
            LevelSource.SELF_SELECTED
        }
        return level to source
    }

    private suspend fun submitWithConflictRetry(
        buildPayload: (expectedProfileVersion: Int) -> Map<String, Any?>,
    ) {
        val initialVersion = readProfileVersion()
        try {
            receipts.submit(
                "saveEnglishLevel",
                commandIdProvider(),
                buildPayload(initialVersion),
                "commandId",
            )
        } catch (error: LearningException) {
            if (error.code != "CONFLICT") throw error
            val freshVersion = readProfileVersion()
            receipts.submit(
                "saveEnglishLevel",
                commandIdProvider(),
                buildPayload(freshVersion),
                "commandId",
            )
        }
    }

    private suspend fun readProfileVersion(): Int {
        val profile = callable.call("getProfile", emptyMap())
        return (profile["profileVersion"] as? Number)?.toInt()
            ?: throw LearningException("INVALID_RESPONSE")
    }

    private fun buildAnswersPayload(
        pack: PlacementTestPack,
        answers: Map<String, Int>,
    ): List<Map<String, Any?>> = pack.questions.map { question ->
        val selectedIndex = answers[question.id]
        val optionId = if (selectedIndex != null && selectedIndex >= 0) {
            question.optionIds.getOrNull(selectedIndex)
        } else {
            null
        }
        mapOf(
            "questionId" to question.id,
            "optionId" to optionId,
        )
    }
}
