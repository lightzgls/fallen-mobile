package com.fallen.domain.model

enum class CefrLevel(val code: String, val titleVi: String, val descriptionVi: String) {
    A1("A1", "A1 · Cơ bản", "Mới bắt đầu hoặc giao tiếp các tình huống quen thuộc."),
    A2("A2", "A2 · Sơ trung cấp", "Hiểu câu thông dụng và trao đổi chủ đề hàng ngày."),
    B1("B1", "B1 · Trung cấp", "Đọc hiểu văn bản ngắn và diễn đạt ý tưởng rõ ràng."),
}

enum class LevelSource { SELF_SELECTED, PLACEMENT_TEST }

data class LearnerProfile(
    val selectedTopicIds: List<String> = emptyList(),
    val level: CefrLevel? = null,
    val levelSource: LevelSource? = null,
    val placementVersion: String? = null,
    val lastScorePercent: Int? = null,
    val updatedAtMillis: Long = 0L,
)

const val DONT_KNOW_OPTION_INDEX = -1

/** [options] explain [targetWord] as it is used in [prompt]; one of them is right. */
data class PlacementQuestion(
    val id: String,
    val targetLevel: CefrLevel,
    val prompt: String,
    val targetWord: String,
    val options: List<String>,
    val correctIndex: Int,
)

data class PlacementThresholds(
    val a2MinPercent: Int = 45,
    val b1MinPercent: Int = 75,
)

data class PlacementTestPack(
    val version: String,
    val questions: List<PlacementQuestion>,
    val thresholds: PlacementThresholds = PlacementThresholds(),
)

data class PlacementResult(
    val level: CefrLevel,
    val version: String,
    val totalCorrect: Int,
    val totalQuestions: Int,
    val scorePercent: Int,
    val levelCorrectCounts: Map<CefrLevel, Int> = emptyMap(),
)

internal object PlacementScorer {
    fun grade(pack: PlacementTestPack, answers: Map<String, Int>): PlacementResult {
        val total = pack.questions.size
        val correct = pack.questions.filter { answers[it.id] == it.correctIndex }
        val scorePercent = if (total == 0) 0 else (correct.size * 100) / total
        val level = when {
            scorePercent >= pack.thresholds.b1MinPercent -> CefrLevel.B1
            scorePercent >= pack.thresholds.a2MinPercent -> CefrLevel.A2
            else -> CefrLevel.A1
        }
        return PlacementResult(
            level = level,
            version = pack.version,
            totalCorrect = correct.size,
            totalQuestions = total,
            scorePercent = scorePercent,
            levelCorrectCounts = CefrLevel.entries.associateWith { entry -> correct.count { it.targetLevel == entry } },
        )
    }
}
