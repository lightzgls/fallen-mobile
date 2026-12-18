package com.fallen.presentation.features.account

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.port.AccountRepository
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test

/** Firebase has signed the learner in; the profile call that follows may still fail. */
class SignInHandoverTest {
    @get:Rule val compose = createComposeRule()

    @Ignore("Fails until LOCAL-06")
    @Test fun guestProgressMovesEvenWhenTheProfileCallFails() {
        val handedOver = mutableListOf<String>()
        compose.setContent {
            FallenTheme(darkTheme = false) {
                SignInScreen(SignedInWithoutProfile(), initializing = false, complete = { handedOver += it }, onClose = {})
            }
        }
        compose.onNodeWithTag("auth_email_input").performTextInput("learner@fallen.local")
        compose.onNodeWithTag("auth_password_input").performTextInput("not-a-real-password")
        compose.onNodeWithTag("auth_primary_submit").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(compose.onRoot().printToString(), listOf("learner"), handedOver)
    }

    private class SignedInWithoutProfile : AccountRepository {
        override var uid: String? = null
        override val email = "learner@fallen.local"
        override val hasPassword = true
        override val hasGoogle = false
        override suspend fun signIn(email: String, password: String) { uid = "learner" }
        override suspend fun ensureProfile(name: String?) = throw LearningException("UNAVAILABLE")
        override suspend fun register(email: String, password: String) = error("unused")
        override suspend fun signInWithGoogle(idToken: String) = error("unused")
        override suspend fun sendEmailVerification() = error("unused")
        override suspend fun reloadEmailVerification() = error("unused")
        override suspend fun resetPassword(email: String) = error("unused")
        override suspend fun profile(): AccountProfile = error("unused")
        override suspend fun saveProfile(id: String, version: Int, name: String, mode: String, assetId: String?) = error("unused")
        override suspend fun changePassword(current: String, replacement: String) = error("unused")
        override suspend fun reauthenticate(password: String) = error("unused")
        override suspend fun reauthenticateWithGoogle(idToken: String) = error("unused")
        override fun signOut() { uid = null }
    }
}
