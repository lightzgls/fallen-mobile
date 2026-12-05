package com.fallen.data.store

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import com.fallen.core.errors.LearningException
import com.fallen.BuildConfig
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.net.URI
import kotlinx.coroutines.suspendCancellableCoroutine

internal data class AccountProfile(
    val displayName: String,
    val version: Int,
    val avatarMode: String,
    val avatarAssetId: String?,
    val avatarUrl: String?,
    val englishLevel: String? = null,
    val interestTopicIds: List<String> = emptyList(),
)

internal class AccountStore(
    private val auth: FirebaseAuth,
    private val callable: LearningCallable,
) {
    private val commands = CommandReceipts(callable)
    val uid get() = auth.currentUser?.uid
    val email get() = auth.currentUser?.email.orEmpty()
    val hasPassword get() = auth.currentUser?.providerData.orEmpty().any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    val hasGoogle get() = auth.currentUser?.providerData.orEmpty().any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).awaitResult()
    }

    suspend fun register(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).awaitResult()
    }

    suspend fun signInWithGoogle(context: Context, clientId: String) {
        auth.signInWithCredential(googleCredential(context, clientId)).awaitResult()
    }

    suspend fun sendEmailVerification() {
        checkNotNull(auth.currentUser).sendEmailVerification().awaitResult()
    }

    suspend fun reloadEmailVerification(): Boolean {
        val user = checkNotNull(auth.currentUser)
        user.reload().awaitResult()
        return user.isEmailVerified
    }

    suspend fun resetPassword(email: String) {
        auth.sendPasswordResetEmail(email).awaitResult()
    }

    suspend fun ensureProfile(name: String? = null) {
        callable.call("ensureProfile", if (name == null) emptyMap() else mapOf("displayName" to name))
    }

    suspend fun profile(): AccountProfile {
        val response = callable.call("getProfile", emptyMap())
        val user = response["user"].asMap()
        return AccountProfile(
            displayName = user["displayName"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            version = (response["profileVersion"] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE"),
            avatarMode = user["avatarMode"] as? String ?: throw LearningException("INVALID_RESPONSE"),
            avatarAssetId = user["avatarAssetId"] as? String,
            avatarUrl = (response["avatarSource"].asMap()["url"] as? String)?.let(::avatarUrl),
            englishLevel = (user["englishLevel"].asMap()["cefrLevel"] as? String)?.takeIf { it in setOf("A1", "A2", "B1") },
            interestTopicIds = (user["interestTopicIds"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
        )
    }

    suspend fun saveProfile(id: String, version: Int, name: String, mode: String, assetId: String?) {
        val payload = buildMap {
            put("expectedProfileVersion", version)
            put("displayName", name)
            put("avatarMode", mode)
            if (assetId != null) put("avatarAssetId", assetId)
        }
        commands.submit("saveProfile", id, payload, "commandId")
    }

    suspend fun changePassword(current: String, replacement: String) {
        reauthenticate(current)
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        try {
            user.updatePassword(replacement).awaitResult()
        } catch (_: FirebaseNetworkException) {
            throw LearningException("PASSWORD_UPDATE_UNKNOWN")
        }
    }

    suspend fun reauthenticate(password: String) {
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        val address = user.email ?: throw LearningException("UNAUTHENTICATED")
        user.reauthenticate(EmailAuthProvider.getCredential(address, password)).awaitResult()
        user.getIdToken(true).awaitResult()
    }

    suspend fun reauthenticateWithGoogle(context: Context, clientId: String) {
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        user.reauthenticate(googleCredential(context, clientId)).awaitResult()
        user.getIdToken(true).awaitResult()
    }

    suspend fun signOut(context: Context) {
        auth.signOut()
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
        }
    }

    private suspend fun googleCredential(context: Context, clientId: String): AuthCredential {
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw LearningException("INVALID_CREDENTIAL")
        }
        return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
    }

    private fun avatarUrl(value: String): String? {
        val uri = URI(value)
        if (uri.scheme == "https") return value
        if (!BuildConfig.USE_FIREBASE_EMULATORS || uri.scheme != "http" || uri.host !in setOf("localhost", "127.0.0.1")) {
            return null
        }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "http://${BuildConfig.EMULATOR_HOST}:${BuildConfig.EMULATOR_STORAGE_PORT}${uri.rawPath}$query"
    }
}

internal suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        when {
            task.isCanceled -> continuation.cancel()
            task.isSuccessful -> continuation.resume(task.result)
            else -> continuation.resumeWithException(task.exception ?: LearningException("UNAVAILABLE"))
        }
    }
}
