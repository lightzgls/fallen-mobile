package com.fallen.data

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.awaitCancellation

/** The phone has Wi-Fi but the backend does not answer: every call fails at once, or never returns. */
internal class UnreachableBackend(private val hangs: Boolean = false) : LearningCallable {
    val calls = CopyOnWriteArrayList<String>()

    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> {
        calls += name
        if (hangs) awaitCancellation()
        throw LearningException("UNAVAILABLE")
    }
}
