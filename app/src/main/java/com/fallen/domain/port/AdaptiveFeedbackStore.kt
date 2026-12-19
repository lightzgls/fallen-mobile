package com.fallen.domain.port

import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.SessionOutcomeRecord

interface AdaptiveFeedbackStore {
    fun record(owner: String, outcome: SessionOutcomeRecord)
    fun history(owner: String): List<SessionOutcomeRecord>
    fun snapshot(owner: String): AdaptiveFeedbackSnapshot
    fun recordEncountered(owner: String, meaningIds: List<String>) {}
    fun encountered(owner: String): Set<String> = emptySet()
    fun clear(owner: String)
}
