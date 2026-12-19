package com.fallen.data.remote

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.AvatarDraft
import com.fallen.domain.port.AvatarRepository
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata

/** Uploads a new avatar through the staging grant in Cloud Storage. */
internal class FirebaseAvatarRepository(private val storage: FirebaseStorage, private val callable: LearningCallable) : AvatarRepository {
    private val commands = CommandReceipts(callable)

    override suspend fun upload(draft: AvatarDraft): String {
        draft.assetId?.let { return it }
        val grant = commands.submit(
            "beginAvatarUpload", draft.uploadId, mapOf("mimeType" to draft.mimeType, "sizeBytes" to draft.bytes.size), "commandId",
        )
        val id = grant["assetId"] as? String ?: throw LearningException("INVALID_RESPONSE")
        val path = grant["stagingPath"] as? String ?: throw LearningException("INVALID_RESPONSE")
        val ref = storage.reference.child(path)
        val metadata = try {
            ref.metadata.awaitResult()
        } catch (failure: StorageException) {
            if (failure.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw failure
            null
        }
        if (metadata == null) {
            ref.putBytes(draft.bytes, StorageMetadata.Builder().setContentType(draft.mimeType).build()).awaitResult()
        }
        callable.call("finalizeAvatar", mapOf("assetId" to id))
        draft.assetId = id
        return id
    }

}
