package com.fallen.domain.port

import com.fallen.domain.model.InterestDraft

/** Interests a learner has picked during onboarding but not yet confirmed. */
internal interface InterestDraftStore {
    fun read(owner: String): InterestDraft
    fun hasDraftOrDecision(owner: String): Boolean
    fun save(owner: String, draft: InterestDraft)
    fun clear(owner: String)
}
