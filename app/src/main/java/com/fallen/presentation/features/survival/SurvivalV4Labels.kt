package com.fallen.presentation.features.survival

import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4Run

internal val V4Run.positionLabel: String
    get() = if (mode == V4Mode.ENDLESS) "Ải ${encounter.stage} · Trận ${encounter.number}"
        else "Ải ${encounter.stage} · Trận ${encounter.number}/12"

internal val V4Run.scoreLabel: String
    get() = if (mode == V4Mode.ENDLESS) "${wins} trận đã vượt" else "${wins}/12 trận thắng"
