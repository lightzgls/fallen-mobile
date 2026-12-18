package com.fallen.debug

import android.content.Context
import com.fallen.data.remote.callable.LearningCallable

/** Debug-only seams; src/release has the same object with no-op bodies. */
internal object DebugHooks {
    /** Lets the sample-data screen switch scenarios (faults, deterministic AI) on top of the real transport. */
    fun wrapCallable(context: Context, transport: LearningCallable): LearningCallable = SampleScenarioCallable(context, transport)
}
