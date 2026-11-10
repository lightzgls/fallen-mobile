package com.fallen.data.store

import android.content.ContentResolver
import android.net.Uri
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AvatarDraft(val bytes: ByteArray, val mimeType: String) {
    val uploadId: String = UUID.randomUUID().toString()
    var assetId: String? = null
}

internal class AvatarStore(private val storage: FirebaseStorage, private val callable: LearningCallable) {
    private val commands = CommandReceipts(callable)

    suspend fun read(resolver: ContentResolver, uri: Uri): AvatarDraft = withContext(Dispatchers.IO) {
        val mime = resolver.getType(uri)
        if (mime !in allowedTypes) throw LearningException("AVATAR_TYPE")
        val stream = resolver.openInputStream(uri) ?: throw LearningException("AVATAR_UNAVAILABLE")
        val output = ByteArrayOutputStream()
        stream.use {
            val buffer = ByteArray(8192)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                if (output.size() + count > maxBytes) throw LearningException("AVATAR_SIZE")
                output.write(buffer, 0, count)
            }
        }
        if (output.size() == 0) throw LearningException("AVATAR_UNAVAILABLE")
        AvatarDraft(output.toByteArray(), checkNotNull(mime))
    }

    suspend fun upload(draft: AvatarDraft): String {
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

    private companion object {
        const val maxBytes = 5 * 1024 * 1024
        val allowedTypes = setOf("image/jpeg", "image/png", "image/webp")
    }
}
