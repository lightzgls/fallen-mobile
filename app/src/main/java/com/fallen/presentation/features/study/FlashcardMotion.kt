package com.fallen.presentation.features.study

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.fallen.domain.model.RatingChoice

/** Maps a completed horizontal drag to the intended rating. The threshold is supplied in pixels
 * after converting a dp design threshold with the active display density. */
internal fun ratingForSwipe(offsetX: Float, thresholdPx: Float, canRate: Boolean): RatingChoice? {
    if (!canRate || kotlin.math.abs(offsetX) < thresholdPx) return null
    return if (offsetX < 0f) RatingChoice.NOT_REMEMBERED else RatingChoice.REMEMBERED
}

/** Shared by the card and its rating buttons so both input paths contend for one submission. */
internal class FlashcardMotionController {
    var requested by mutableStateOf<RatingChoice?>(null)
        private set
    var isEligible by mutableStateOf(false)
        private set
    var isLocked by mutableStateOf(false)
        private set
    var awaitingViewModel by mutableStateOf(false)
        private set
    private var pendingChoice: RatingChoice? = null
    private var existingPendingChoice: RatingChoice? = null

    fun updateEligibility(eligible: Boolean, pendingRating: RatingChoice?) {
        existingPendingChoice = pendingRating
        isEligible = eligible
    }

    fun request(choice: RatingChoice): Boolean {
        if (!isEligible || isLocked || (existingPendingChoice != null && existingPendingChoice != choice)) return false
        isLocked = true
        pendingChoice = choice
        requested = choice
        return true
    }

    fun beginAnimation(): Boolean = isLocked && requested != null

    fun consume(choice: RatingChoice) {
        if (!isLocked || requested != choice) return
        requested = null
        awaitingViewModel = true
    }

    fun release() {
        isLocked = false
        awaitingViewModel = false
        pendingChoice = null
    }

    fun shouldRestoreAfterResponse(viewModelBusy: Boolean, error: String?): Boolean = awaitingViewModel && !viewModelBusy && error != null
}
