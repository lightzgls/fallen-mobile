package com.fallen.data.local.learning

import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.SourceContent
import com.fallen.domain.model.mergeTopicRecalls
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.port.LocalDictionaryEntry
import java.time.Instant

internal data class Membership(
    var active: Boolean,
    var version: Int,
    var origin: String,
    val savedAt: Long = 0,
)

internal data class ReviewPlan(
    var level: Int,
    var due: String,
    var version: Int,
    var cycle: String,
)

internal data class SessionItem(
    val word: Word,
    val plan: ReviewPlan? = null,
    val membershipVersion: Int = 0,
    var rated: Boolean = false,
    /** Set in a suggested session, whose words come from several topics. */
    val topicId: String? = null,
)

internal data class LocalSession(
    val id: String,
    val srs: Boolean,
    val source: StudySource,
    val items: MutableList<SessionItem>,
    var index: Int = 0,
    var remembered: Int = 0,
    var forgotten: Int = 0,
    var ended: Boolean = false,
    val forgottenIds: MutableList<String> = mutableListOf(),
)

internal data class CommandReceipt(val kind: String, val payload: String, val result: String)

internal data class TopicMemory(
    val topicId: String,
    val releaseId: String,
    val learnedAt: String,
    val lastReviewDay: String? = null,
) {
    fun mergedWith(other: TopicMemory) = copy(
        learnedAt = minOf(Instant.parse(learnedAt), Instant.parse(other.learnedAt)).toString(),
        lastReviewDay = listOfNotNull(lastReviewDay, other.lastReviewDay).maxOrNull(),
    )
}

internal data class OfflineTopicCandidate(
    val word: Word,
    val level: TopicLevel = TopicLevel.A1,
)

internal data class OfflineTopicPack(
    val releaseId: String,
    /** Best first. */
    val candidates: List<OfflineTopicCandidate>,
)

internal data class OfflineTopic(
    val words: List<Word> = emptyList(),
    val learned: Set<String> = emptySet(),
    val recalls: List<TopicRecall> = emptyList(),
    val levels: Map<String, TopicLevel> = emptyMap(),
) {
    fun mergedWith(other: OfflineTopic) = OfflineTopic(
        words = (words + other.words).distinctBy { it.topicMeaningId },
        learned = learned + other.learned,
        recalls = mergeTopicRecalls(recalls, other.recalls),
        levels = other.levels + levels,
    )
}

internal class LocalLearningState {
    val offlineTopics = linkedMapOf<String, OfflineTopic>()
    val topicMemories = linkedMapOf<String, TopicMemory>()
    val deckSources = linkedMapOf<String, SourceContent>()
    val rememberedDays = linkedMapOf<String, String>()
    /** Everything practised on a day. */
    val activityDays = linkedMapOf<String, Int>()
    /** The part of a day that was not flashcards, by [activityKey]. */
    val activityKinds = linkedMapOf<String, Int>()
    /** The same counts from the learner's other devices, by "device|day". */
    val otherActivityDays = linkedMapOf<String, Int>()
    val otherActivityKinds = linkedMapOf<String, Int>()
    val words = linkedMapOf<String, Word>()
    val originals = linkedMapOf<String, LocalDictionaryEntry>()
    val memberships = linkedMapOf<String, Membership>()
    val plans = linkedMapOf<String, ReviewPlan>()
    val sessions = linkedMapOf<String, LocalSession>()
    val memories = linkedMapOf<String, Int>()
    val places = linkedMapOf<String, String?>()
    val placeVersions = linkedMapOf<String, Int>()
    val receipts = linkedMapOf<String, CommandReceipt>()
    var serial = 0L
    var lastStudyTopicId: String? = null
    /** Names this device's counts among the learner's devices; set by the first sync. */
    var deviceId: String? = null
    /** True once the records of an account older than syncing were read. */
    var accountImported = false

    fun nextId(prefix: String): String = "$prefix:${++serial}"
}

internal fun activityKey(day: String, kind: ActivityKind) = "$day:${kind.name}"
