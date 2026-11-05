package com.fallen.data.remote.dto

import com.fallen.core.errors.LearningException
import com.fallen.domain.model.RatingReceipt
import com.fallen.domain.model.RatingRequest

/** Mirrors `saveRatingSchema`: its idempotency key is eventId, never commandId. */
internal data class SaveRatingRequestDto(
    val sessionId: String,
    val wordId: String,
    val choice: String,
    val eventId: String,
    val expectedMemoryVersion: Int,
    val expectedPlaceVersion: Int? = null,
    val expectedPlanVersion: Int? = null,
    val cycleId: String? = null,
    val membershipVersion: Int? = null,
) {
    /** The shared receipt helper appends [eventId] under the contract's id field. */
    fun commandPayload(): Map<String, Any?> = buildMap {
        put("sessionId", sessionId)
        put("wordId", wordId)
        put("choice", choice)
        put("expectedMemoryVersion", expectedMemoryVersion)
        expectedPlaceVersion?.let { put("expectedPlaceVersion", it) }
        expectedPlanVersion?.let { put("expectedPlanVersion", it) }
        cycleId?.let { put("cycleId", it) }
        membershipVersion?.let { put("membershipVersion", it) }
    }

    companion object {
        fun from(request: RatingRequest) = SaveRatingRequestDto(
            sessionId = request.sessionId,
            wordId = request.wordId,
            choice = request.choice.name,
            eventId = request.eventId,
            expectedMemoryVersion = request.context.memoryVersion,
            expectedPlaceVersion = request.context.placeVersion,
            expectedPlanVersion = request.context.planVersion,
            cycleId = request.context.cycleId,
            membershipVersion = request.context.membershipVersion,
        )
    }
}

internal object SaveRatingReceiptDto {
    fun toDomain(raw: Map<String, Any?>): RatingReceipt {
        val completed = raw["completed"] as? Boolean
            ?: throw LearningException("INVALID_RESPONSE", "Rating receipt is missing completed")
        return RatingReceipt(completed, raw["nextWordId"] as? String)
    }
}
