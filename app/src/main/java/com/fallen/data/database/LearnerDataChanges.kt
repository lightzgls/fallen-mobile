package com.fallen.data.database

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Counts writes to the stores on this device, so a sync can follow a change without polling. */
internal object LearnerDataChanges {
    private val mutable = MutableStateFlow(0)
    val revision: StateFlow<Int> = mutable.asStateFlow()

    fun mark() = mutable.update { it + 1 }
}
