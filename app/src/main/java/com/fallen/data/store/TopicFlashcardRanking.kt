package com.fallen.data.store

import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.domain.model.TopicDifficulty
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import java.time.LocalDate
import com.fallen.domain.model.topicMeaningId

internal fun selectTopicFlashcards(
    candidates: List<OfflineTopicCandidate>,
    collected: Set<String>,
    queries: List<String>,
    difficulty: TopicDifficulty,
    recalls: List<TopicRecall>,
    today: LocalDate,
    limit: Int,
): List<Word> {
    val recent = recalls.asSequence()
        .filter { it.level == difficulty.level && it.day in today.minusDays(7)..today }
        .sortedByDescending { it.day }
        .distinctBy { it.meaningId }
        .take(6)
        .toList()
    val needsPractice = recent.size >= 3 && recent.map { it.day }.distinct().size >= 2 &&
        recent.count { !it.remembered } * 2 >= recent.size
    val easierLevel = (difficulty.level.ordinal - 1).coerceAtLeast(0)
    val regular = candidates.filter { it.level <= difficulty.level }
    val matches = regular.groupingBy { lookupKey(it.word.spelling) }.eachCount()
    val queryScore = queries.take(12).mapIndexed { index, query -> lookupKey(query) to (12 - index) }
        .groupingBy { it.first }.fold(0) { score, query -> minOf(24, score + query.second) }

    val ordered = regular.sortedWith(compareBy<OfflineTopicCandidate> {
        if (needsPractice) kotlin.math.abs(it.level.ordinal - easierLevel) else 0
    }.thenByDescending {
        val spelling = lookupKey(it.word.spelling)
        // A bare lookup cannot select between two senses of the same headword.
        if (matches[spelling] == 1) queryScore[spelling] ?: 0 else 0
    }.thenBy {
        it.word.topicMeaningId in collected
    }.thenByDescending {
        it.level
    }).distinctBy { lookupKey(it.word.spelling) }

    val regularSpellings = regular.mapTo(hashSetOf()) { lookupKey(it.word.spelling) }
    val challenges = if (needsPractice) emptyList() else candidates.asSequence()
        .filter { it.level == difficulty.challengeLevel && lookupKey(it.word.spelling) !in regularSpellings }
        .sortedBy { it.word.topicMeaningId in collected }
        .distinctBy { lookupKey(it.word.spelling) }
        .take(minOf(limit, difficulty.challengeCount))
        .toList()
    return (ordered.take(limit - challenges.size) + challenges).map(OfflineTopicCandidate::word)
}
