package com.fallen.data.learner

import com.fallen.domain.model.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import com.fallen.data.database.LocalLearningState
import com.fallen.data.database.LocalSession
import com.fallen.data.database.SessionItem
import com.fallen.data.database.TopicMemory

/** Keeps what a rating says about one meaning, and the topic lists that contain it. */
internal fun recordTopicRating(
    state: LocalLearningState,
    session: LocalSession,
    item: SessionItem,
    request: RatingRequest,
    day: String,
    now: Instant,
) {
    val word = item.word
    val meaningId = word.meanings.singleOrNull()?.id ?: return
    val remembered = request.choice == RatingChoice.REMEMBERED
    val previous = state.topicMemories[meaningId]
    val memory: TopicMemory
    if (previous == null) {
        if (!remembered) return
        val (source, studied) = if (session.source.hasNoPlace) session.source to item else {
            state.sessions.values.reversed().filter { it.source.hasNoPlace }.firstNotNullOfOrNull { past ->
                past.items.firstOrNull { it.rated && it.word.meanings.singleOrNull()?.id == meaningId }?.let { past.source to it }
            } ?: return
        }
        val topicId = studied.topicId ?: source.deckId.orEmpty().removePrefix("topic:")
        val releaseId = word.releaseId ?: source.revisionId ?: return
        memory = TopicMemory(topicId, releaseId, now.toString())
    } else {
        if (previous.lastReviewDay?.let { it >= day } == true ||
            now < Instant.parse(previous.learnedAt).plus(Duration.ofDays(1))
        ) return
        memory = previous.copy(lastReviewDay = day)
    }
    state.topicMemories[meaningId] = memory
    state.offlineTopics.toMap().forEach { (topicId, offline) ->
        val level = offline.levels[meaningId]
        if (level != null || offline.words.any { it.meanings.singleOrNull()?.id == meaningId }) {
            val recalls = if (previous != null && level != null) {
                mergeTopicRecalls(offline.recalls, listOf(TopicRecall(meaningId, level, LocalDate.parse(day), remembered)))
            } else offline.recalls
            state.offlineTopics[topicId] = offline.copy(learned = offline.learned + meaningId, recalls = recalls)
        }
    }
}
