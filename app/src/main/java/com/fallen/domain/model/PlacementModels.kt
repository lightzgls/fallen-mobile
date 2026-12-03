package com.fallen.domain.model

enum class CefrLevel(val code: String, val titleVi: String, val descriptionVi: String) {
    A1("A1", "A1 · Cơ bản", "Mới bắt đầu hoặc giao tiếp các tình huống quen thuộc."),
    A2("A2", "A2 · Sơ trung cấp", "Hiểu câu thông dụng và trao đổi chủ đề hàng ngày."),
    B1("B1", "B1 · Trung cấp", "Đọc hiểu văn bản ngắn và diễn đạt ý tưởng rõ ràng."),
}

enum class PlacementSkill(val code: String, val titleVi: String) {
    VOCABULARY_IN_CONTEXT("VOCABULARY_IN_CONTEXT", "Từ vựng trong ngữ cảnh"),
    READING("READING", "Đọc hiểu"),
    LISTENING("LISTENING", "Nghe hiểu"),
}

enum class LevelSource { SELF_SELECTED, PLACEMENT_TEST }

data class LearnerProfile(
    val selectedTopicIds: List<String> = emptyList(),
    val level: CefrLevel? = null,
    val levelSource: LevelSource? = null,
    val prioritySkills: List<PlacementSkill> = emptyList(),
    val placementVersion: String? = null,
    val lastScorePercent: Int? = null,
    val updatedAtMillis: Long = 0L,
)

const val DONT_KNOW_OPTION_INDEX = -1

data class PlacementQuestion(
    val id: String,
    val skill: PlacementSkill,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val targetLevel: CefrLevel,
    val passage: String? = null,
    val audioText: String? = null,
    val optionIds: List<String> = listOf("a", "b", "c", "d"),
    val targetWord: String? = null,
)

data class PlacementThresholds(
    val a2MinPercent: Int = 45,
    val b1MinPercent: Int = 75,
    val weakSkillMaxPercent: Int = 60,
)

data class PlacementTestPack(
    val version: String,
    val estimatedMinutes: Int,
    val thresholds: PlacementThresholds,
    val questions: List<PlacementQuestion>,
    val isRemoteGraded: Boolean = false,
)

data class PlacementResult(
    val level: CefrLevel,
    val version: String,
    val totalCorrect: Int,
    val totalQuestions: Int,
    val scorePercent: Int,
    val skillScores: Map<PlacementSkill, Int>,
    val prioritySkills: List<PlacementSkill>,
    val levelCorrectCounts: Map<CefrLevel, Int> = emptyMap(),
)

internal object PlacementScorer {
    fun grade(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult {
        val total = pack.questions.size
        val correct = pack.questions.count { question -> answers[question.id] == question.correctIndex }
        val scorePercent = if (total == 0) 0 else (correct * 100) / total
        val level = when {
            scorePercent >= pack.thresholds.b1MinPercent -> CefrLevel.B1
            scorePercent >= pack.thresholds.a2MinPercent -> CefrLevel.A2
            else -> CefrLevel.A1
        }
        val skillScores = linkedMapOf<PlacementSkill, Int>()
        for (skill in PlacementSkill.entries) {
            val items = pack.questions.filter { it.skill == skill }
            if (items.isNotEmpty()) {
                val hits = items.count { question -> answers[question.id] == question.correctIndex }
                skillScores[skill] = (hits * 100) / items.size
            }
        }
        val weak = skillScores.filterValues { it <= pack.thresholds.weakSkillMaxPercent }
            .entries
            .sortedBy { it.value }
            .map { it.key }
        val prioritySkills = if (weak.isNotEmpty() || scorePercent == 100) {
            weak
        } else {
            listOfNotNull(skillScores.minByOrNull { it.value }?.key)
        }
        return PlacementResult(
            level = level,
            version = pack.version,
            totalCorrect = correct,
            totalQuestions = total,
            scorePercent = scorePercent,
            skillScores = skillScores,
            prioritySkills = prioritySkills,
        )
    }
}
