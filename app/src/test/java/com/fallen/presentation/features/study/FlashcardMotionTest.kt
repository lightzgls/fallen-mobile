package com.fallen.presentation.features.study

import com.fallen.domain.model.RatingChoice
import org.junit.Assert.*
import org.junit.Test

class FlashcardMotionTest {
    @Test fun swipeNeedsRevealedCardAndDpConvertedThreshold() {
        val thresholdPx = 288f // 96 dp at 3x density
        assertNull(ratingForSwipe(-400f, thresholdPx, canRate = false))
        assertNull(ratingForSwipe(-287f, thresholdPx, canRate = true))
        assertEquals(RatingChoice.NOT_REMEMBERED, ratingForSwipe(-288f, thresholdPx, canRate = true))
        assertEquals(RatingChoice.REMEMBERED, ratingForSwipe(320f, thresholdPx, canRate = true))
    }

    @Test fun oneGestureOrButtonRequestOwnsTheCardUntilTheViewModelResponds() {
        val controller = FlashcardMotionController()
        assertFalse(controller.request(RatingChoice.REMEMBERED)) // not revealed

        controller.updateEligibility(eligible = true, pendingRating = null)
        assertTrue(controller.request(RatingChoice.NOT_REMEMBERED))
        assertFalse(controller.request(RatingChoice.NOT_REMEMBERED)) // double tap / gesture race
        assertFalse(controller.request(RatingChoice.REMEMBERED))

        assertTrue(controller.beginAnimation())
        controller.consume(RatingChoice.NOT_REMEMBERED)
        assertFalse(controller.shouldRestoreAfterResponse(viewModelBusy = false, error = null))
        assertFalse(controller.shouldRestoreAfterResponse(viewModelBusy = true, error = "offline"))
        assertTrue(controller.shouldRestoreAfterResponse(viewModelBusy = false, error = "offline"))
        controller.release()

        // A retained failed request may be retried with its original choice only.
        controller.updateEligibility(eligible = true, pendingRating = RatingChoice.NOT_REMEMBERED)
        assertFalse(controller.request(RatingChoice.REMEMBERED))
        assertTrue(controller.request(RatingChoice.NOT_REMEMBERED))
    }
}
