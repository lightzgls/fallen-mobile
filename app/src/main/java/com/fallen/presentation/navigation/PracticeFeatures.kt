package com.fallen.presentation.navigation

import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.SurvivalV4Repository

/** The games. The app layer builds them; sample data has none. */
internal interface PracticeFeatures {
    /** Match and listen games. */
    val games: GameRepository
    /** A new Survival repository for this learner; the caller closes it. */
    fun survival(): SurvivalV4Repository
}
