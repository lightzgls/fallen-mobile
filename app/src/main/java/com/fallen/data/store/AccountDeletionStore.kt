package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.local.DeletionReceipt
import com.fallen.data.remote.callable.LearningCallable
import java.security.MessageDigest

internal class AccountDeletionStore(private val callable: LearningCallable) {
    suspend fun retentionDays(): Int {
        val result = callable.call("getDeletionInfo", emptyMap())
        return (result["retentionDays"] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
    }

    suspend fun submit(receipt: DeletionReceipt) {
        val hash = MessageDigest.getInstance("SHA-256").digest(receipt.statusToken.encodeToByteArray())
        val response = callable.call("requestDeletion", mapOf(
            "commandId" to receipt.jobId, "statusTokenHash" to hash.joinToString("") { "%02x".format(it) },
        ))
        if (response["jobId"] != receipt.jobId) throw LearningException("INVALID_RESPONSE")
    }

    suspend fun status(receipt: DeletionReceipt): String {
        val response = callable.call("getDeletionStatus", mapOf("jobId" to receipt.jobId, "statusToken" to receipt.statusToken))
        return response["state"] as? String ?: throw LearningException("INVALID_RESPONSE")
    }
}
