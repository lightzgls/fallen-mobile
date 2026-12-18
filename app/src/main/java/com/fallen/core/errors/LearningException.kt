package com.fallen.core.errors

class LearningException(val code: String, message: String = code) : Exception(message)

/** Error codes after which a write may still have reached the server, so the same command id must be retried. */
internal val uncertainCallableWrites = setOf(
    "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN", "INVALID_RESPONSE", "COMMAND_PENDING",
)
