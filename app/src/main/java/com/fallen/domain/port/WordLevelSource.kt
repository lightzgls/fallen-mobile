package com.fallen.domain.port

import com.fallen.domain.model.WordLevel

/** Finds CEFR levels for meanings whose word was stored without one. Unknown meanings are left out. */
fun interface WordLevelSource {
    suspend fun levels(meaningIds: Set<String>): Map<String, WordLevel>
}
