package com.fallen.presentation.navigation

import com.fallen.domain.port.ChatRepository
import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.SurvivalV4Repository

/** Features that need the backend or the offline game engine. The app layer builds it; null in demo mode. */
internal interface ConnectedFeatures {
    /** Match and listen games: on the device for guests, or null when a guest has none. */
    val games: GameRepository?
    /** Conversation practice; null for guests. */
    val chat: ChatRepository?
    /** Whether guests can play Survival Endless on the device. */
    val offlineSurvival: Boolean
    val profiles: LearnerProfileStore
    /** A new Survival repository for this learner; the caller closes it. */
    fun survival(): SurvivalV4Repository
}
