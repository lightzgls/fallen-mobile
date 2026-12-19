package com.fallen.data.local.learning

import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.SourceContent
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.VocabularyChange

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

internal data class TopicStudyEvent(
    val commandId: String,
    val topicId: String,
    val releaseId: String,
    val meaningId: String,
    val occurredAt: String,
    val outcome: String = "LEARNED",
)

internal data class TopicMemory(
    val topicId: String,
    val releaseId: String,
    val learnedAt: String,
    val lastReviewDay: String? = null,
)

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
    val pending: Set<String> = emptySet(),
    val hasSyncedCollection: Boolean = false,
    val recalls: List<TopicRecall> = emptyList(),
    val levels: Map<String, TopicLevel> = emptyMap(),
)

internal class LocalLearningState {
    val offlineTopics = linkedMapOf<String, OfflineTopic>()
    val topicMemories = linkedMapOf<String, TopicMemory>()
    val pendingTopicStudy = linkedMapOf<String, TopicStudyEvent>()
    val deckSources = linkedMapOf<String, SourceContent>()
    val rememberedDays = linkedMapOf<String, String>()
    /** Everything practised on a day. */
    val activityDays = linkedMapOf<String, Int>()
    /** The part of a day that was not flashcards, by [activityKey]. */
    val activityKinds = linkedMapOf<String, Int>()
    val words = linkedMapOf<String, Word>()
    val originals = linkedMapOf<String, LocalDictionaryEntry>()
    val memberships = linkedMapOf<String, Membership>()
    val plans = linkedMapOf<String, ReviewPlan>()
    val sessions = linkedMapOf<String, LocalSession>()
    val memories = linkedMapOf<String, Int>()
    val places = linkedMapOf<String, String?>()
    val placeVersions = linkedMapOf<String, Int>()
    val receipts = linkedMapOf<String, CommandReceipt>()
    val pendingVocabulary = linkedMapOf<String, VocabularyChange>()
    val cloudMemberships = linkedMapOf<String, Int>()
    var serial = 0L
    var lastStudyTopicId: String? = null

    fun nextId(prefix: String): String = "$prefix:${++serial}"
}

internal fun activityKey(day: String, kind: ActivityKind) = "$day:${kind.name}"
