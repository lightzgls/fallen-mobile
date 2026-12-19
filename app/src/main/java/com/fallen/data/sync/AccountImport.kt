package com.fallen.data.sync

import com.fallen.core.errors.LearningException
import com.fallen.data.content.TopicSenses
import com.fallen.data.remote.LearningResponseMapper
import com.fallen.data.remote.PublicImages
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.model.studyDay
import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RemoteMembership
import com.fallen.domain.port.RemoteReviewPlan
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** What the backend knew about one topic. */
internal data class AccountTopic(
    val words: List<Word> = emptyList(),
    val learned: Set<String> = emptySet(),
    val recalls: List<TopicRecall> = emptyList(),
    /** Meaning id to the time it was learned and the last day it was reviewed. */
    val studied: Map<String, Pair<String, String?>> = emptyMap(),
)

/** One day's answers as the backend counted them. */
internal data class AccountDay(val day: String, val total: Int, val kinds: Map<ActivityKind, Int>)

/** Everything an account had on the backend before the app kept its records on the device. */
internal data class AccountRecords(
    val saved: List<RemoteMembership>,
    val topics: Map<String, AccountTopic>,
    val days: List<AccountDay>,
)

/**
 * Reads an older account once through the Callables that used to run its studying. Only the first
 * device does this; the others get the result with the account's synced rows.
 */
internal class AccountImport(
    private val callable: LearningCallable,
    private val images: PublicImages,
    private val learning: (String) -> SQLiteLocalLearningStore,
    private val content: TopicSenses,
    private val profile: suspend () -> AccountProfile,
    private val profiles: LearnerProfileStore,
    private val interests: InterestDraftStore,
) {
    /** True when it added records; false when the account was read before. */
    suspend fun run(owner: String): Boolean {
        if (learning(owner).hasAccountRecords()) return false
        val records = coroutineScope {
            val topics = content.topics().map { topic -> async { topic.id to topic(topic.id) } }
            val days = async { days() }
            AccountRecords(saved(owner), topics.awaitAll().toMap(), days.await())
        }
        keepChoices(owner, profile())
        learning(owner).addAccountRecords(records)
        return true
    }

    private suspend fun saved(owner: String): List<RemoteMembership> = buildList {
        var cursor: String? = null
        do {
            val page = callable.call("syncVocabulary", listOfNotNull("action" to "list", "owner" to owner, cursor?.let { "cursor" to it }).toMap())
            (page["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")).mapTo(this) { it.asMap().savedWord() }
            cursor = (page["cursor"] as? String)?.ifBlank { null }
        } while (cursor != null)
    }

    private suspend fun topic(id: String): AccountTopic {
        var result = AccountTopic()
        var after: Long? = null
        do {
            val page = callable.call("getTopicCollection", listOfNotNull("topicId" to id, after?.let { "after" to it }).toMap())
            result = AccountTopic(
                words = result.words + rows(page, "items").map { it.topicWord() },
                learned = result.learned + (page["learnedMeaningIds"] as? List<*>).orEmpty().filterIsInstance<String>(),
                recalls = result.recalls + rows(page, "reviewEvidence").mapNotNull { row ->
                    TopicRecall(
                        row["meaningId"] as? String ?: return@mapNotNull null,
                        TopicLevel.parse(row["cefr"] as? String) ?: return@mapNotNull null,
                        LocalDate.parse(row["day"] as? String ?: return@mapNotNull null),
                        row["remembered"] as? Boolean ?: return@mapNotNull null,
                    )
                },
                studied = result.studied + rows(page, "studiedMeanings").mapNotNull { row ->
                    val meaning = row["meaningId"] as? String ?: return@mapNotNull null
                    val learnedAt = row["learnedAt"] as? String ?: return@mapNotNull null
                    meaning to (learnedAt to row["lastReviewDay"] as? String)
                },
            )
            after = (page["nextPosition"] as? Number)?.toLong()
        } while (after != null)
        return result
    }

    private suspend fun days(): List<AccountDay> {
        val today = studyDay()
        val page = callable.call("getLearningDays", mapOf("from" to today.minusDays(364).toString(), "to" to today.toString()))
        return rows(page, "items").map { row ->
            AccountDay(
                row["dayKey"] as? String ?: throw LearningException("INVALID_RESPONSE"),
                row.number("totalCount"),
                mapOf(
                    ActivityKind.REVIEW to row.number("srsCount"),
                    ActivityKind.MATCH to row.number("matchCount"),
                    ActivityKind.LISTEN to row.number("listenCount"),
                    ActivityKind.SURVIVAL to row.number("survivalCount"),
                ).filterValues { it > 0 },
            )
        }
    }

    /** The account's level and interests, unless this device already has the account's own. */
    private fun keepChoices(owner: String, account: AccountProfile) {
        val current = profiles.read(owner)
        val level = CefrLevel.entries.firstOrNull { it.code == account.englishLevel }
        val adopted = current.updatedAtMillis == 0L
        if (level != null && (current.level == null || adopted)) {
            profiles.save(
                owner,
                current.copy(level = level, levelSource = LevelSource.SELF_SELECTED, updatedAtMillis = System.currentTimeMillis()),
            )
        }
        if (account.interestTopicIds.isNotEmpty() && (!interests.hasDraftOrDecision(owner) || adopted)) {
            interests.save(owner, InterestDraft(selectedTopicIds = account.interestTopicIds, completed = true))
            profiles.save(owner, profiles.read(owner).copy(selectedTopicIds = account.interestTopicIds))
        }
    }

    private fun rows(page: Map<String, Any?>, name: String): List<Map<String, Any?>> =
        (page[name] as? List<*>).orEmpty().map { it.asMap() }

    private suspend fun Map<String, Any?>.savedWord(): RemoteMembership {
        val plan = this["plan"].asMap().takeIf { it.isNotEmpty() }?.let {
            RemoteReviewPlan(it.number("level"), it["dueDate"] as? String ?: "", it.number("version"), it["cycleId"] as? String ?: "")
        }
        return RemoteMembership(
            id = this["wordId"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            version = number("membershipVersion"),
            active = this["active"] as? Boolean ?: throw LearningException("INVALID_RESPONSE"),
            word = this["word"].asMap().takeIf { it.isNotEmpty() }?.let { images.resolve(LearningResponseMapper.word(it)) },
            plan = plan,
        )
    }

    private fun Map<String, Any?>.number(name: String): Int = (this[name] as? Number)?.toInt() ?: 0

    private fun Map<String, Any?>.topicWord(): Word {
        val meaning = this["meaning"].asMap()
        if (meaning["id"] == null || meaning["id"] != this["meaningId"]) throw LearningException("INVALID_RESPONSE")
        return LearningResponseMapper.word(this + mapOf("meanings" to listOf(meaning)))
    }
}
