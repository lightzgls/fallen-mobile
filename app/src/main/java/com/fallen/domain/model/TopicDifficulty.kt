package com.fallen.domain.model

import java.time.LocalDate

internal enum class TopicLevel {
    A1, A2, B1;

    companion object {
        fun parse(value: String?): TopicLevel? = entries.firstOrNull { it.name == value }
    }
}

internal data class TopicRecall(
    val meaningId: String,
    val level: TopicLevel,
    val day: LocalDate,
    val remembered: Boolean,
)

internal data class TopicDifficulty(
    val level: TopicLevel,
    val challengeLevel: TopicLevel? = null,
    val challengeCount: Int = 0,
)

internal fun mergeTopicRecalls(first: List<TopicRecall>, second: List<TopicRecall>): List<TopicRecall> =
    (first + second).distinctBy { it.meaningId to it.day }.sortedBy { it.day }.takeLast(30)

internal fun selectTopicDifficulty(initial: TopicLevel, recalls: List<TopicRecall>, today: LocalDate): TopicDifficulty {
    val byLevel = recalls.filter { it.day >= today.minusDays(21) && it.day <= today }.groupBy { it.level }
    fun mastered(level: TopicLevel): Boolean {
        val evidence = byLevel[level].orEmpty()
        val correct = evidence.filter { it.remembered }
        return correct.map { it.meaningId }.distinct().size >= 3 &&
            correct.map { it.day }.distinct().size >= 2 &&
            correct.size * 5 >= evidence.size * 4
    }
    var index = initial.ordinal
    val levels = TopicLevel.entries
    while (index < levels.lastIndex && mastered(levels[index]) && mastered(levels[index + 1])) index++
    val current = levels[index]
    val next = levels.getOrNull(index + 1)
    if (next == null || !mastered(current)) return TopicDifficulty(current)
    val nextEvidence = byLevel[next].orEmpty()
    val missed = nextEvidence.count { !it.remembered }
    return TopicDifficulty(current, next, if (missed > 0 && missed * 2 >= nextEvidence.size) 1 else 2)
}
