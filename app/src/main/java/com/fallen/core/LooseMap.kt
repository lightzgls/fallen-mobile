package com.fallen.core

/** Reads a nested value of a response or a script result as a map; anything else reads as empty. */
@Suppress("UNCHECKED_CAST")
internal fun Any?.asMap(): Map<String, Any?> = this as? Map<String, Any?> ?: emptyMap()
