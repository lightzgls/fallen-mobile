package com.fallen.presentation.features.survival

import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRun

internal val SurvivalRun.positionLabel: String
    get() = if (mode == SurvivalMode.ENDLESS) "Ải ${encounter.stage} · Trận ${encounter.number}"
        else "Ải ${encounter.stage} · Trận ${encounter.number}/12"

internal val SurvivalRun.scoreLabel: String
    get() = if (mode == SurvivalMode.ENDLESS) "${wins} trận đã vượt" else "${wins}/12 trận thắng"
