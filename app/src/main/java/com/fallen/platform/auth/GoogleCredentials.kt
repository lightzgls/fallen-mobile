package com.fallen.platform.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.fallen.core.errors.LearningException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** Asks Credential Manager for a Google account; [context] must be an Activity so the picker can show. */
internal object GoogleCredentials {
    suspend fun idToken(context: Context, clientId: String): String {
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(context).getCredential(context, request).credential
        } catch (_: NoCredentialException) {
            throw LearningException("NO_GOOGLE_ACCOUNT")
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw LearningException("INVALID_CREDENTIAL")
        }
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }

    /** Forgets the account chosen last time, so the next sign-in asks again. */
    suspend fun clear(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
        }
    }
}
