package com.fallen.domain.port

import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.SessionOutcomeRecord

interface AdaptiveFeedbackStore {
    fun record(owner: String, outcome: SessionOutcomeRecord)
    fun history(owner: String): List<SessionOutcomeRecord>
    fun snapshot(owner: String): AdaptiveFeedbackSnapshot
    fun recordEncountered(owner: String, meaningIds: List<String>) {}
    fun encountered(owner: String): Set<String> = emptySet()
    fun clear(owner: String)
}

/** Topic answers waiting to reach the backend; they survive restarts until the backend acknowledges them. */
interface TopicStudyOutbox {
    suspend fun enqueue(owner: String, batch: PendingTopicStudyBatch)
    suspend fun pending(owner: String): List<PendingTopicStudyBatch>
    suspend fun remove(owner: String, commandId: String)
    suspend fun clear(owner: String)
}
