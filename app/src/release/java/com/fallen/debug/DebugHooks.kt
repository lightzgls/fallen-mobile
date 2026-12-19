package com.fallen.debug

import android.content.Context
import com.fallen.data.remote.callable.LearningCallable

/** Release builds ship no scenario code or fixtures; see the debug source set for the real hooks. */
internal object DebugHooks {
    @Suppress("UNUSED_PARAMETER")
    fun wrapCallable(context: Context, transport: LearningCallable): LearningCallable = transport
}
