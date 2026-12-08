package com.fallen.domain.model

enum class AdaptiveSessionSourceType { RECOMMENDED, SRS_REVIEW, DECK_OR_SAVED }

enum class TopicStudyOutcome { LEARNED, REMEMBERED, NOT_REMEMBERED }

data class TopicStudyAttempt(
    val meaningId: String,
    val outcome: TopicStudyOutcome,
    val occurredAtIso: String,
)

data class PendingTopicStudyBatch(
    val commandId: String,
    val releaseId: String,
    val topicId: String,
    val attempts: List<TopicStudyAttempt>,
    val createdAtMillis: Long,
)

/**
 * Persisted record of a delivered session and its outcome, used both for immediate
 * next-session adaptation (ADP-01) and future 7-day retention comparison (ADP-02).
 */
data class SessionOutcomeRecord(
    val sessionId: String,
    val sourceType: AdaptiveSessionSourceType,
    val modelVersion: String,
    val topicId: String? = null,
    val level: CefrLevel? = null,
    val deliveredWordIds: List<String>,
    val deliveredMeaningIds: List<String> = emptyList(),
    val rememberedWordIds: List<String>,
    val forgottenWordIds: List<String>,
    val practiceMissedWordIds: List<String> = emptyList(),
    val completedAtMillis: Long,
) {
    val totalRated: Int get() = rememberedWordIds.size + forgottenWordIds.size
    val accuracyPercent: Int?
        get() = if (totalRated == 0) null else (rememberedWordIds.size * 100) / totalRated
}

data class AdaptiveFeedbackSnapshot(
    val recentOutcomes: List<SessionOutcomeRecord> = emptyList(),
    val learnedMeaningIds: Set<String> = emptySet(),
    val forgottenWordIds: List<String> = emptyList(),
    val masteredWordIds: Set<String> = emptySet(),
    val recentAccuracyPercent: Int? = null,
    val completedSessionCount: Int = 0,
) {
    val hasHistory: Boolean get() = completedSessionCount > 0

    internal val rememberedMeaningIds: Set<String>
        get() = recentOutcomes.flatMap { outcome ->
            outcome.deliveredWordIds.zip(outcome.deliveredMeaningIds)
                .filter { (wordId, _) -> wordId in outcome.rememberedWordIds }
                .map { (_, meaningId) -> meaningId }
        }.toSet()

    internal val encounteredMeaningIds: Set<String>
        get() = recentOutcomes.flatMap { outcome ->
            val rated = (outcome.rememberedWordIds + outcome.forgottenWordIds).toSet()
            outcome.deliveredWordIds.zip(outcome.deliveredMeaningIds)
                .filter { (wordId, _) -> wordId in rated }
                .map { (_, meaningId) -> meaningId }
        }.toSet()
}

data class AdaptationSummary(
    val reasonLabel: String,
    val reinforcedWordIds: List<String> = emptyList(),
    val challengeWordIds: List<String> = emptyList(),
    val effectiveLevel: CefrLevel,
    val levelAdjusted: Boolean = false,
)
