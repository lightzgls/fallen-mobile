package com.fallen.domain.model

import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

internal data class AccountProfile(
    val displayName: String,
    val version: Int,
    val avatarMode: String,
    val avatarAssetId: String?,
    val avatarUrl: String?,
    val englishLevel: String? = null,
    val interestTopicIds: List<String> = emptyList(),
)

/** An avatar picked on the device, waiting to be uploaded; [assetId] is set once the upload is final. */
internal class AvatarDraft(val bytes: ByteArray, val mimeType: String) {
    val uploadId: String = UUID.randomUUID().toString()
    var assetId: String? = null
}

/** Proof of a deletion request, kept on the device so its status can still be checked after sign-out. */
internal data class DeletionReceipt(
    val uid: String,
    val jobId: String = UUID.randomUUID().toString(),
    val statusToken: String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ByteArray(32).also(SecureRandom()::nextBytes)),
    val accepted: Boolean = false,
)
