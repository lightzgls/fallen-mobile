package com.fallen.data.sync

import com.fallen.data.content.TopicSenses
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.local.learning.LocalLearningState
import com.fallen.data.local.learning.Membership
import com.fallen.data.local.learning.OfflineTopic
import com.fallen.data.local.learning.ReviewPlan
import com.fallen.domain.model.LocalReviewSchedule
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.model.mergeTopicRecalls
import com.fallen.domain.model.studyDay
import com.fallen.domain.model.topicMeaningId
import java.time.LocalDate
import java.util.UUID
import org.json.JSONObject

/**
 * Saved words, review plans, topics and daily activity. Versions, sessions and command receipts
 * only guard writes on one device, so they stay there.
 */
internal class LearningRecords(
    private val database: LocalLearningDatabase,
    private val content: TopicSenses,
) : SyncedRecords {
    override suspend fun read(owner: String): Map<RowKey, String> {
        if (database.read(owner, "meta") { it.deviceId } == null) {
            database.transaction(owner) { state -> state.deviceId = state.deviceId ?: UUID.randomUUID().toString().take(8) }
        }
        return database.read(owner, *STORED) { it.rows() }
    }

    override suspend fun write(owner: String, changes: Map<RowKey, RowChange>): Set<RowKey> {
        val own = changes.filterKeys { it.collection in COLLECTIONS }
        if (own.isEmpty()) return emptySet()
        // The topic words another device collected come out of the content this build ships.
        val senses = content.senses(
            own.filter { (key, change) -> key.collection == TOPIC_WORDS && change.to != null }.keys.map { it.key.substringAfter('|') },
        )
        return database.transaction(owner) { state ->
            val current = state.rows()
            val skipped = own.filter { (key, change) -> current[key] != change.from }.keys
            (own - skipped).entries.sortedBy { (key, change) -> position(key, change.to) }
                .forEach { (key, change) -> state.apply(key, change.to, senses) }
            state.settlePlans()
            skipped
        }
    }

    /** Topic words join a collection in the order they were handed out; other records have no order. */
    private fun position(row: RowKey, value: String?): Int =
        if (row.collection == TOPIC_WORDS && value != null) JSONObject(value).optInt("position") else 0

    private fun LocalLearningState.rows(): Map<RowKey, String> = buildMap {
        fun row(collection: String, key: String, value: Any) = put(RowKey(collection, key), value.toString())
        memberships.forEach { (id, saved) ->
            row(SAVED, id, JSONObject().put("active", saved.active).put("origin", saved.origin).put("savedAt", saved.savedAt))
            if (saved.active) {
                words[id]?.let { row(WORDS, id, LocalLearningCodec.word(it)) }
                originals[id]?.let { row(ORIGINALS, id, LocalLearningCodec.entry(it)) }
                plans[id]?.let { row(PLANS, id, JSONObject().put("level", it.level).put("due", it.due)) }
            }
        }
        rememberedDays.forEach { (id, day) -> row(REMEMBERED, id, day) }
        memories.forEach { (id, count) -> row(MEMORIES, id, count) }
        topicMemories.forEach { (id, memory) -> row(TOPIC_MEMORIES, id, LocalLearningCodec.topicMemory(memory)) }
        offlineTopics.forEach { (topic, collected) ->
            collected.words.forEachIndexed { position, word ->
                val id = word.topicMeaningId
                row(TOPIC_WORDS, "$topic|$id", JSONObject()
                    .put("learned", id in collected.learned).put("level", collected.levels[id]?.name)
                    .put("position", position))
            }
            collected.recalls.forEach { recall ->
                row(TOPIC_RECALLS, "$topic|${recall.meaningId}|${recall.day}",
                    JSONObject().put("level", recall.level.name).put("remembered", recall.remembered))
            }
        }
        places.forEach { (source, word) -> row(PLACES, source, JSONObject().put("next", word ?: JSONObject.NULL)) }
        activityDays.forEach { (day, count) -> row(DAYS, "$deviceId|$day", count) }
        activityKinds.forEach { (day, count) -> row(DAY_KINDS, "$deviceId|$day", count) }
        otherActivityDays.forEach { (day, count) -> row(DAYS, day, count) }
        otherActivityKinds.forEach { (day, count) -> row(DAY_KINDS, day, count) }
        lastStudyTopicId?.let { row(ACCOUNT, "lastTopic", it) }
        if (accountImported) row(ACCOUNT, "imported", true)
    }

    private fun LocalLearningState.apply(row: RowKey, value: String?, senses: Map<String, Word>) {
        val key = row.key
        when (row.collection) {
            SAVED -> {
                val previous = memberships[key]
                val saved = value?.let(::JSONObject)
                memberships[key] = Membership(
                    active = saved?.getBoolean("active") == true,
                    version = (previous?.version ?: 0) + 1,
                    origin = saved?.optString("origin") ?: previous?.origin.orEmpty(),
                    savedAt = saved?.optLong("savedAt") ?: previous?.savedAt ?: 0,
                )
            }
            WORDS -> value?.let { LocalLearningCodec.readWord(JSONObject(it)) }?.let { word ->
                if (word.version >= (words[key]?.version ?: 0)) words[key] = word
            }
            ORIGINALS -> value?.let { originals[key] = LocalLearningCodec.readEntry(JSONObject(it)) }
            PLANS -> if (value == null) plans.remove(key) else {
                val (level, due) = JSONObject(value).let { it.getInt("level") to it.getString("due") }
                val previous = plans[key]
                plans[key] = previous?.copy(level = level, due = due, version = previous.version + 1)
                    ?: ReviewPlan(level, due, 1, nextId("local-cycle"))
            }
            REMEMBERED -> rememberedDays.keep(key, value)
            MEMORIES -> memories.keep(key, value?.toInt())
            TOPIC_MEMORIES -> topicMemories.keep(key, value?.let { LocalLearningCodec.readTopicMemory(JSONObject(it)) })
            TOPIC_WORDS -> applyTopicWord(key.substringBefore('|'), key.substringAfter('|'), value?.let(::JSONObject), senses)
            TOPIC_RECALLS -> {
                val (topic, meaning, day) = key.split('|')
                val collected = offlineTopics[topic] ?: OfflineTopic()
                val others = collected.recalls.filterNot { it.meaningId == meaning && it.day.toString() == day }
                val recall = value?.let(::JSONObject)?.let {
                    TopicRecall(meaning, TopicLevel.parse(it.getString("level")) ?: return, LocalDate.parse(day), it.getBoolean("remembered"))
                }
                offlineTopics[topic] = collected.copy(recalls = mergeTopicRecalls(others, listOfNotNull(recall)))
            }
            PLACES -> {
                if (value == null) places.remove(key) else places[key] = JSONObject(value).let { if (it.isNull("next")) null else it.getString("next") }
                placeVersions[key] = (placeVersions[key] ?: 0) + 1
            }
            DAYS -> applyCount(key, value, activityDays, otherActivityDays)
            DAY_KINDS -> applyCount(key, value, activityKinds, otherActivityKinds)
            ACCOUNT -> if (key == "lastTopic") lastStudyTopicId = value else accountImported = value != null
        }
    }

    private fun LocalLearningState.applyTopicWord(topic: String, id: String, value: JSONObject?, senses: Map<String, Word>) {
        val collected = offlineTopics[topic] ?: OfflineTopic()
        val known = collected.words.any { it.topicMeaningId == id }
        offlineTopics[topic] = if (value == null) {
            collected.copy(words = collected.words.filterNot { it.topicMeaningId == id }, learned = collected.learned - id)
        } else {
            val word = if (known) null else senses[id] ?: return
            val level = TopicLevel.parse(value.optString("level"))
            collected.copy(
                words = collected.words + listOfNotNull(word),
                learned = if (value.getBoolean("learned")) collected.learned + id else collected.learned - id,
                levels = if (level == null) collected.levels else collected.levels + (id to level),
            )
        }
    }

    /** This device's own counts are the ones it adds to; those of the others are only shown. */
    private fun LocalLearningState.applyCount(key: String, value: String?, own: MutableMap<String, Int>, others: MutableMap<String, Int>) {
        if (key.substringBefore('|') == deviceId) own.keep(key.substringAfter('|'), value?.toInt())
        else others.keep(key, value?.toInt())
    }

    /** Every saved word has a review plan, and only those do. */
    private fun LocalLearningState.settlePlans() {
        plans.keys.retainAll { memberships[it]?.active == true }
        for (id in memberships.filterValues { it.active }.keys - plans.keys) {
            plans[id] = ReviewPlan(1, LocalReviewSchedule.dueDate(studyDay(), 1).toString(), 1, nextId("local-cycle"))
        }
    }

    private fun <T : Any> MutableMap<String, T>.keep(key: String, value: T?) {
        if (value == null) remove(key) else put(key, value)
    }

    companion object {
        const val SAVED = "saved"
        const val WORDS = "words"
        const val ORIGINALS = "originals"
        const val PLANS = "plans"
        const val REMEMBERED = "remembered"
        const val MEMORIES = "memories"
        const val TOPIC_MEMORIES = "topicMemories"
        const val TOPIC_WORDS = "topicWords"
        const val TOPIC_RECALLS = "topicRecalls"
        const val PLACES = "places"
        const val DAYS = "days"
        const val DAY_KINDS = "dayKinds"
        const val ACCOUNT = "account"
        private val COLLECTIONS = setOf(
            SAVED, WORDS, ORIGINALS, PLANS, REMEMBERED, MEMORIES, TOPIC_MEMORIES, TOPIC_WORDS, TOPIC_RECALLS,
            PLACES, DAYS, DAY_KINDS, ACCOUNT,
        )

        /** The collections of the store itself that [rows] reads. */
        private val STORED = arrayOf(
            "meta", "memberships", "words", "originals", "plans", "rememberedDays", "memories", "topicMemories", "offlineTopics",
            "places", "activityDays", "activityKinds", "otherActivityDays", "otherActivityKinds",
        )
    }
}
