package com.fallen.data.remote

import com.fallen.BuildConfig
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.port.AccountRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import java.net.URI

/** Firebase Auth sign-in plus the profile callables. */
internal class FirebaseAccountRepository(
    private val auth: FirebaseAuth,
    private val callable: LearningCallable,
) : AccountRepository {
    private val commands = CommandReceipts(callable)
    override val uid: String? get() = auth.currentUser?.uid
    override val email: String get() = auth.currentUser?.email.orEmpty()
    override val hasPassword: Boolean get() = auth.currentUser?.providerData.orEmpty().any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    override val hasGoogle: Boolean get() = auth.currentUser?.providerData.orEmpty().any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

    override suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).awaitResult()
    }

    override suspend fun register(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).awaitResult()
    }

    override suspend fun signInWithGoogle(idToken: String) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).awaitResult()
    }

    override suspend fun sendEmailVerification() {
        checkNotNull(auth.currentUser).sendEmailVerification().awaitResult()
    }

    override suspend fun reloadEmailVerification(): Boolean {
        val user = checkNotNull(auth.currentUser)
        user.reload().awaitResult()
        return user.isEmailVerified
    }

    override suspend fun resetPassword(email: String) {
        auth.sendPasswordResetEmail(email).awaitResult()
    }

    override suspend fun ensureProfile(name: String?) {
        callable.call("ensureProfile", if (name == null) emptyMap() else mapOf("displayName" to name))
    }

    override suspend fun profile(): AccountProfile {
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

    override suspend fun saveProfile(id: String, version: Int, name: String, mode: String, assetId: String?) {
        val payload = buildMap {
            put("expectedProfileVersion", version)
            put("displayName", name)
            put("avatarMode", mode)
            if (assetId != null) put("avatarAssetId", assetId)
        }
        commands.submit("saveProfile", id, payload, "commandId")
    }

    override suspend fun changePassword(current: String, replacement: String) {
        reauthenticate(current)
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        try {
            user.updatePassword(replacement).awaitResult()
        } catch (_: FirebaseNetworkException) {
            throw LearningException("PASSWORD_UPDATE_UNKNOWN")
        }
    }

    override suspend fun reauthenticate(password: String) {
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        val address = user.email ?: throw LearningException("UNAUTHENTICATED")
        user.reauthenticate(EmailAuthProvider.getCredential(address, password)).awaitResult()
        user.getIdToken(true).awaitResult()
    }

    override suspend fun reauthenticateWithGoogle(idToken: String) {
        val user = auth.currentUser ?: throw LearningException("UNAUTHENTICATED")
        user.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).awaitResult()
        user.getIdToken(true).awaitResult()
    }

    override fun signOut() {
        auth.signOut()
    }

    private fun avatarUrl(value: String): String? {
        val uri = URI(value)
        if (uri.scheme == "https") return value
        if (!BuildConfig.USE_FIREBASE_EMULATORS || uri.scheme != "http" || uri.host !in setOf("localhost", "127.0.0.1")) {
            return null
        }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "http://${BuildConfig.EMULATOR_HOST}:9199${uri.rawPath}$query"
    }
}
