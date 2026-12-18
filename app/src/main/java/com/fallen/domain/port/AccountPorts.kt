package com.fallen.domain.port

import com.fallen.domain.model.AccountProfile
import com.fallen.domain.model.AvatarDraft
import com.fallen.domain.model.DeletionReceipt

/** The signed-in account: sign-in methods, password changes and the public profile. */
internal interface AccountRepository {
    val uid: String?
    val email: String
    val hasPassword: Boolean
    val hasGoogle: Boolean
    suspend fun signIn(email: String, password: String)
    suspend fun register(email: String, password: String)
    suspend fun signInWithGoogle(idToken: String)
    suspend fun sendEmailVerification()
    suspend fun reloadEmailVerification(): Boolean
    suspend fun resetPassword(email: String)
    suspend fun ensureProfile(name: String? = null)
    suspend fun profile(): AccountProfile
    suspend fun saveProfile(id: String, version: Int, name: String, mode: String, assetId: String?)
    suspend fun changePassword(current: String, replacement: String)
    suspend fun reauthenticate(password: String)
    suspend fun reauthenticateWithGoogle(idToken: String)
    fun signOut()
}

internal interface AvatarRepository {
    /** Uploads the draft once and returns its asset id; repeated calls reuse the first upload. */
    suspend fun upload(draft: AvatarDraft): String
}

internal interface AccountDeletionRepository {
    suspend fun retentionDays(): Int
    suspend fun submit(receipt: DeletionReceipt)
    /** The job state the backend reports. */
    suspend fun status(receipt: DeletionReceipt): String
}

/** The one pending deletion receipt on this device. */
internal interface DeletionReceiptStore {
    fun read(): DeletionReceipt?
    /** Returns once the receipt is on disk, so a deletion interrupted by a restart can be resumed. */
    suspend fun save(receipt: DeletionReceipt)
    suspend fun clear()
}
