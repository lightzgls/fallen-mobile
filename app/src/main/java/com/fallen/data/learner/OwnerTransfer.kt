package com.fallen.data.learner

import com.fallen.data.game.SurvivalSaves
import com.fallen.data.local.LocalAdaptiveFeedbackStore
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.local.LocalRecommendedSessionCache
import com.fallen.data.local.OnboardingDraftStore
import com.fallen.data.local.room.RoomHistoryStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.GUEST_OWNER
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Hands everything a guest did on this device to the account that signs in. Each store moves its
 * records in one write, so an interrupted transfer continues where it stopped and nothing counts twice.
 */
internal class OwnerTransfer(
    private val learning: (String) -> SQLiteLocalLearningStore,
    private val history: RoomHistoryStore,
    private val profiles: LocalLearnerProfileStore,
    private val interests: OnboardingDraftStore,
    private val feedback: LocalAdaptiveFeedbackStore,
    private val suggestions: LocalRecommendedSessionCache,
    private val survival: SurvivalSaves,
) {
    private val lock = Mutex()

    suspend fun adopt(account: String, guest: String = GUEST_OWNER) = lock.withLock {
        learning(account).adoptGuestVocabularyFrom(guest)
        history.move(guest, account)
        feedback.move(guest, account)
        suggestions.read(guest)?.let { session ->
            if (suggestions.read(account) == null) suggestions.save(account, session)
            suggestions.clear(guest)
        }
        survival.move(guest, account)
        copyChoices(guest, account)
    }

    /** The account's own topics and level stay; the guest keeps theirs for the next time nobody is signed in. */
    private fun copyChoices(guest: String, account: String) {
        if (!interests.hasDraftOrDecision(account) && interests.hasDraftOrDecision(guest)) {
            interests.save(account, interests.read(guest))
        }
        val own = profiles.read(account)
        val guests = profiles.read(guest)
        if (own.level == null && own.selectedTopicIds.isEmpty() && (guests.level != null || guests.selectedTopicIds.isNotEmpty())) {
            // No date: what the account chose on another device comes before a guest's choice.
            profiles.save(account, guests.copy(updatedAtMillis = 0))
        }
    }
}
