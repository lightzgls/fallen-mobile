package com.fallen.data.remote.callable

import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import com.fallen.core.errors.LearningException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.fallen.core.errors.uncertainCallableWrites

/** Transport only. Domain request and receipt mapping belong to the store. */
internal fun interface LearningCallable {
    suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?>

    suspend fun callNullable(name: String, payload: Map<String, Any?>): Map<String, Any?>? = call(name, payload)
}

internal class FirebaseLearningCallable(private val functions: FirebaseFunctions) : LearningCallable {
    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> =
        callNullable(name, payload) ?: throw invalidResponse(name)

    override suspend fun callNullable(name: String, payload: Map<String, Any?>): Map<String, Any?>? =
        suspendCancellableCoroutine { continuation ->
            functions.getHttpsCallable(name).apply { setTimeout(timeoutSeconds(name), TimeUnit.SECONDS) }
                .call(payload).addOnCompleteListener { task ->
                if (!continuation.isActive) return@addOnCompleteListener
                if (task.isSuccessful) {
                    val data = task.result.data
                    val result = data.asMap()
                    when {
                        data == null -> continuation.resume(null)
                        result.isNotEmpty() -> continuation.resume(result)
                        else -> continuation.resumeWithException(invalidResponse(name))
                    }
                } else {
                    val cause = task.exception ?: IllegalStateException("Firebase callable failed without an exception")
                    val error = cause as? FirebaseFunctionsException
                    val businessCode = error?.details.asMap()["code"] as? String
                    val code = businessCode ?: error?.code?.name ?: "UNAVAILABLE"
                    val failure = LearningException(code, "$name callable failed ($code)")
                    failure.initCause(cause)
                    continuation.resumeWithException(failure)
                }
            }
        }

    /**
     * Firebase waits 70 seconds by default, long enough that a screen looks frozen. Reads give up sooner and
     * fail with DEADLINE_EXCEEDED, which callers already treat as an uncertain result; AI chat replies keep the
     * longer wait.
     */
    private fun timeoutSeconds(name: String): Long = if (name in SLOW_CALLABLES) 70 else 20

    private companion object {
        val SLOW_CALLABLES = setOf("startChat", "sendMessage", "acknowledgeTurn", "endChat", "getChatSummary")
    }

    private fun invalidResponse(name: String) =
        LearningException("INVALID_RESPONSE", "$name callable returned an empty response")
}

/** Server stores receipts by command ID. Reconcile before replaying an uncertain write. */
internal class CommandReceipts(private val callable: LearningCallable) {
    suspend fun submit(name: String, id: String, payload: Map<String, Any?>, idField: String): Map<String, Any?> {
        val request = payload + (idField to id)
        try {
            val response = callable.call(name, request)
            if (response["status"] != "IN_PROGRESS") return response
        } catch (error: LearningException) {
            if (error.code !in uncertainCallableWrites) throw error
        }
        return reconcile(name, id, request)
    }

    suspend fun recover(name: String, id: String, payload: Map<String, Any?>, idField: String): Map<String, Any?> =
        reconcile(name, id, payload + (idField to id))

    private suspend fun reconcile(name: String, id: String, request: Map<String, Any?>): Map<String, Any?> {
        val status = try {
            callable.call("getCommandStatus", mapOf("commandId" to id))
        } catch (error: LearningException) {
            if (error.code in uncertainCallableWrites) throw error
            throw LearningException("COMMAND_PENDING").apply { initCause(error) }
        }
        return when (status["status"]) {
            "SUCCEEDED" -> status["receipt"].asMap().takeIf { it.isNotEmpty() }
                ?: throw LearningException("INVALID_RESPONSE")
            "ABSENT" -> callable.call(name, request).also {
                if (it["status"] == "IN_PROGRESS") throw LearningException("COMMAND_PENDING")
            }
            "FAILED" -> throw LearningException(status["error"].asMap()["code"] as? String ?: "COMMAND_FAILED")
            else -> throw LearningException("COMMAND_PENDING")
        }
    }

}

@Suppress("UNCHECKED_CAST")
internal fun Any?.asMap(): Map<String, Any?> = this as? Map<String, Any?> ?: emptyMap()
