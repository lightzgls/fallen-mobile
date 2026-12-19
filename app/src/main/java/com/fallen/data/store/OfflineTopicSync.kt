package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.OfflineTopic
import com.fallen.data.local.learning.TopicMemory
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.model.mergeTopicRecalls
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.domain.model.topicMeaningId

private const val SYNC_BATCH_SIZE = 30
private const val BACKGROUND_SYNC_TIMEOUT_MILLIS = 12_000L

/** Backs up an account's topic collections and study results; nothing on screen waits for it. */
internal class OfflineTopicSync(
    private val callable: LearningCallable,
    private val local: SQLiteLocalLearningStore,
    private val collectionChanged: () -> Unit,
) {
    private val studyLock = Mutex()
    private val collectionLock = Mutex()

    suspend fun refreshCollection(topicId: String) = bestEffort {
        syncOfflineTopic(topicId, pull = true)
    }

    private suspend fun bestEffort(action: suspend () -> Unit) {
        try {
            withTimeoutOrNull(BACKGROUND_SYNC_TIMEOUT_MILLIS) { action() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Unacknowledged changes stay on disk for the next sync.
        }
    }

    suspend fun syncStudy(inBatches: Boolean = false) = studyLock.withLock {
        val queued = local.pendingTopicStudy()
        var offset = 0
        while (offset < queued.size) {
            val first = queued[offset]
            var end = offset + 1
            while (inBatches && end < queued.size && end - offset < SYNC_BATCH_SIZE &&
                queued[end].releaseId == first.releaseId && queued[end].topicId == first.topicId
            ) {
                end++
            }
            val batch = queued.subList(offset, end)
            val commandId = if (batch.size == 1) first.commandId else UUID.nameUUIDFromBytes(
                batch.joinToString(",") { it.commandId }.toByteArray(Charsets.UTF_8),
            ).toString()
            val payload = mapOf(
                "commandId" to commandId,
                "topicId" to first.topicId,
                "releaseId" to first.releaseId,
                "attempts" to batch.map { event ->
                    mapOf("meaningId" to event.meaningId, "outcome" to event.outcome, "occurredAt" to event.occurredAt)
                },
            )
            try {
                callable.call("recordTopicStudy", payload)
            } catch (error: LearningException) {
                // The active catalog cannot accept results for a retired release.
                if (error.code != "RELEASE_UNAVAILABLE") throw error
            }
            local.acknowledgeTopicStudy(batch.map { it.commandId })
            offset = end
        }
    }

    suspend fun syncPendingTopics(activeTopicId: String?) = bestEffort {
        for (topicId in (local.pendingOfflineTopicIds() + listOfNotNull(activeTopicId)).distinct()) {
            syncOfflineTopic(topicId)
        }
        syncStudy(inBatches = true)
    }

    suspend fun syncOfflineTopic(topicId: String, pull: Boolean = false) = collectionLock.withLock {
        val state = local.offlineTopic(topicId) ?: return@withLock
        val pending = state.words.filter { it.topicMeaningId in state.pending }
        uploadCollection(topicId, pending)
        val hadRatings = local.pendingTopicStudy().isNotEmpty()
        if (hadRatings) syncStudy(inBatches = true)
        if (pull || pending.isNotEmpty() || hadRatings || !state.hasSyncedCollection) {
            pullCollection(topicId, state)
        }
    }

    private suspend fun uploadCollection(topicId: String, pending: List<Word>) {
        for ((releaseId, words) in pending.groupBy { it.releaseId }) {
            if (releaseId == null) continue
            for (chunk in words.chunked(SYNC_BATCH_SIZE)) {
                val ids = chunk.map(Word::topicMeaningId)
                val response = callable.call("syncOfflineTopic", mapOf(
                    "topicId" to topicId,
                    "releaseId" to releaseId,
                    "meaningIds" to ids,
                ))
                if (response["meaningIds"] != ids) throw LearningException("INVALID_RESPONSE")
                val acknowledged = ids.toSet()
                local.updateOfflineTopic(topicId) { it.copy(pending = it.pending - acknowledged) }
            }
        }
    }

    private suspend fun pullCollection(topicId: String, initial: OfflineTopic) {
        var after: Long? = null
        var previous = initial
        do {
            val page = collectedPage(topicId, after)
            val updated = local.updateOfflineTopic(topicId) { current ->
                current.copy(
                    words = (current.words + page.words).distinctBy(Word::topicMeaningId),
                    learned = current.learned + page.learnedMeaningIds,
                    recalls = mergeTopicRecalls(current.recalls, page.recalls),
                    hasSyncedCollection = page.nextPosition == null,
                )
            }
            if (updated.words != previous.words || updated.learned != previous.learned || updated.recalls != previous.recalls) {
                collectionChanged()
            }
            previous = updated
            after = page.nextPosition
        } while (after != null)
    }

    private data class CollectionPage(
        val words: List<Word>,
        val learnedMeaningIds: Set<String>,
        val recalls: List<TopicRecall>,
        val nextPosition: Long?,
    )

    private suspend fun collectedPage(topicId: String, after: Long?): CollectionPage {
        val response = callable.call("getTopicCollection", buildMap {
            put("topicId", topicId)
            if (after != null) put("after", after)
        })
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        val words = items.map { it.asMap().topicWord() }
        val releases = words.associate { it.topicMeaningId to it.releaseId }
        val memories = (response["studiedMeanings"] as? List<*>).orEmpty().mapNotNull { item ->
            val row = item.asMap()
            val meaningId = row["meaningId"] as? String ?: return@mapNotNull null
            val releaseId = releases[meaningId] ?: return@mapNotNull null
            val learnedAt = row["learnedAt"] as? String ?: return@mapNotNull null
            meaningId to TopicMemory(topicId, releaseId, learnedAt, row["lastReviewDay"] as? String)
        }.toMap()
        local.mergeTopicMemories(memories)
        val recalls = (response["reviewEvidence"] as? List<*>).orEmpty().mapNotNull { item ->
            val row = item.asMap()
            val meaningId = row["meaningId"] as? String ?: return@mapNotNull null
            val cefr = TopicLevel.parse(row["cefr"] as? String) ?: return@mapNotNull null
            val day = row["day"] as? String ?: return@mapNotNull null
            val remembered = row["remembered"] as? Boolean ?: return@mapNotNull null
            TopicRecall(meaningId, cefr, LocalDate.parse(day), remembered)
        }
        return CollectionPage(
            words = words,
            learnedMeaningIds = (response["learnedMeaningIds"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
            recalls = recalls,
            nextPosition = (response["nextPosition"] as? Number)?.toLong(),
        )
    }
}
