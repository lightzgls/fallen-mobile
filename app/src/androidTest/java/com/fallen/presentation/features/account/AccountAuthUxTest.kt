package com.fallen.presentation.features.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import com.fallen.domain.model.AccountProfile
import com.fallen.presentation.features.account.AuthBusyAction
import com.fallen.presentation.features.account.AuthPage
import com.fallen.presentation.features.account.ChangePasswordContent
import com.fallen.presentation.features.account.DeleteAccountContent
import com.fallen.presentation.features.account.DeletionConfirmContent
import com.fallen.presentation.features.account.DeletionStatusContent
import com.fallen.presentation.features.account.EditProfileCardContent
import com.fallen.presentation.features.account.ProfileContent
import com.fallen.presentation.features.account.SignInContent
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.studyPreview
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountAuthUxTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun signInAndRegisterSupportImeChainPasswordStrengthAndIsolateVisibility() {
        var page by mutableStateOf(AuthPage.SIGN_IN)
        var email by mutableStateOf("")
        var password by mutableStateOf("")
        var confirmation by mutableStateOf("")
        var name by mutableStateOf("")
        var attempted by mutableStateOf(false)
        var signInCalls by mutableIntStateOf(0)
        var registerCalls by mutableIntStateOf(0)
        var resetCalls by mutableIntStateOf(0)

        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize()) {
                    SignInContent(
                        page = page,
                        initializing = false,
                        accountEmail = "",
                        email = email,
                        password = password,
                        confirmation = confirmation,
                        name = name,
                        attempted = attempted,
                        verificationSent = false,
                        busyAction = AuthBusyAction.NONE,
                        error = null,
                        guestProgress = "2 từ đã lưu · 1 từ đã học",
                        googleAvailable = false,
                        onEmailChange = { email = it },
                        onPasswordChange = { password = it },
                        onConfirmationChange = { confirmation = it },
                        onNameChange = { name = it },
                        onNavigate = { target ->
                            page = target
                            password = ""
                            confirmation = ""
                            attempted = false
                        },
                        onSubmitSignIn = {
                            attempted = true
                            if (email.isNotBlank() && password.isNotBlank()) signInCalls++
                        },
                        onSubmitRegister = {
                            attempted = true
                            if (email.isNotBlank() && password.length >= 6 && confirmation == password) registerCalls++
                        },
                        onSubmitReset = {
                            attempted = true
                            if (email.isNotBlank()) {
                                resetCalls++
                                page = AuthPage.CHECK_EMAIL
                            }
                        },
                        onSignInWithGoogle = {},
                        onCheckVerified = {},
                        onSendVerification = {},
                        onSkipVerify = {},
                        onRetryInit = {},
                        onBack = {},
                        onClose = {},
                    )
                }
            }
        }

        compose.studyPreview("signin")
        compose.onNodeWithTag("auth_google_button").performScrollTo().assertHeightIsAtLeast(56.dp).assertIsNotEnabled()
        compose.onNodeWithText("Đăng nhập Google chưa được kích hoạt trên bản dựng này. Hãy sử dụng email và mật khẩu ở trên.")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("auth_forgot_password").performScrollTo().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("auth_switch_mode").performScrollTo().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("auth_continue_guest").performScrollTo().assertHeightIsAtLeast(48.dp)

        compose.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("learner@fallen.local")
        compose.onNodeWithTag("auth_email_input").performImeAction()
        compose.onNodeWithTag("auth_password_input").assertIsFocused()
        compose.onNodeWithTag("auth_password_input").performTextInput("Local-demo-2026!")

        compose.onNodeWithTag("auth_password_toggle").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Ẩn Mật khẩu").assertIsDisplayed()

        compose.onNodeWithTag("auth_password_input").performImeAction()
        assertEquals(1, signInCalls)

        compose.onNodeWithTag("auth_switch_mode").performScrollTo().performClick()
        compose.onNodeWithTag("auth_password_input").performScrollTo()
        compose.onNodeWithContentDescription("Hiện Mật khẩu").assertIsDisplayed()

        compose.onNodeWithTag("auth_password_input").performTextInput("abc")
        compose.onNodeWithTag("password_strength_label").performScrollTo()
        compose.onNodeWithText("Chưa đủ độ dài").assertIsDisplayed()

        compose.onNodeWithTag("auth_password_input").performScrollTo().performTextReplacement("Local-demo-2026!")
        compose.onNodeWithTag("password_strength_label").performScrollTo()
        compose.onNodeWithText("Mạnh").assertIsDisplayed()

        compose.onNodeWithTag("auth_email_input").performScrollTo().performImeAction()
        compose.onNodeWithTag("auth_password_input").assertIsFocused()
        compose.onNodeWithTag("auth_password_input").performImeAction()
        compose.onNodeWithTag("auth_confirm_input").assertIsFocused()
        compose.onNodeWithTag("auth_confirm_input").performTextInput("Local-demo-2026!")
        compose.onNodeWithTag("auth_confirm_input").performImeAction()
        compose.onNodeWithTag("auth_name_input").assertIsFocused()
        compose.onNodeWithTag("auth_name_input").performTextInput("Minh")
        compose.onNodeWithText("4/50").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("auth_name_input").performImeAction()
        assertEquals(1, registerCalls)
    }

    @Test
    fun editProfileHasEqualHeightButtonsAvatarTapAndEscapeHatchInDarkLargeFont() {
        var editing by mutableStateOf(false)
        var notice by mutableStateOf<String?>("Đã lưu hồ sơ.")
        var displayName by mutableStateOf("Nguyễn Hoàng Minh")
        var uncertainSave by mutableStateOf(false)
        var pickAvatarCalls by mutableIntStateOf(0)
        var forceCloseCalls by mutableIntStateOf(0)
        var fontScale by mutableStateOf(1.0f)

        val profile = AccountProfile(
            displayName = "Nguyễn Hoàng Minh",
            version = 1,
            avatarMode = "DEFAULT",
            avatarAssetId = null,
            avatarUrl = null,
        )

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        ProfileContent(
                            profile = profile,
                            email = "learner@fallen.local",
                            hasPassword = true,
                            hasGoogle = false,
                            editing = editing,
                            error = null,
                            notice = notice,
                            onBack = {},
                            onRetry = {},
                            onStartEdit = {
                                notice = null
                                editing = true
                            },
                            onChangePassword = {},
                            onRequestSignOut = {},
                            onRequestDelete = {},
                        ) {
                            EditProfileCardContent(
                                displayName = displayName,
                                avatarUrl = null,
                                avatarPreview = null,
                                canResetAvatar = false,
                                dirty = displayName.trim() != profile.displayName,
                                busy = false,
                                uncertainSave = uncertainSave,
                                error = if (uncertainSave) "Chưa hoàn tất thao tác. Hãy thử lại." else null,
                                onNameChange = { displayName = it },
                                onPickAvatar = { pickAvatarCalls++ },
                                onUseDefaultAvatar = {},
                                onCancel = { editing = false },
                                onForceClose = {
                                    forceCloseCalls++
                                    editing = false
                                    uncertainSave = false
                                },
                                onSave = {},
                            )
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Đã lưu hồ sơ.").assertIsDisplayed()
        compose.onNodeWithText("learner@fallen.local").assertIsDisplayed()
        compose.onNodeWithTag("profile_edit_button").assertHeightIsAtLeast(48.dp).performClick()

        compose.onNodeWithTag("edit_profile_card").assertIsDisplayed()
        compose.onNodeWithTag("profile_sign_out").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("profile_delete_account").performScrollTo().assertIsNotEnabled()

        compose.onNodeWithTag("edit_profile_avatar").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, pickAvatarCalls)

        compose.onNodeWithTag("edit_profile_cancel").performScrollTo()
        val cancelHeight = compose.onNodeWithTag("edit_profile_cancel").fetchSemanticsNode().boundsInRoot.height
        val saveHeight = compose.onNodeWithTag("edit_profile_save").fetchSemanticsNode().boundsInRoot.height
        assertTrue("Cancel ($cancelHeight) and Save ($saveHeight) buttons must match height", abs(cancelHeight - saveHeight) <= 2f)
        compose.onNodeWithTag("edit_profile_cancel").assertHeightIsAtLeast(56.dp)
        compose.onNodeWithTag("edit_profile_save").assertHeightIsAtLeast(56.dp)

        fontScale = 1.3f
        compose.onNodeWithTag("edit_profile_name_input").performScrollTo().performTextReplacement("Learner Renamed")
        compose.onNodeWithText("15/50").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("edit_profile_save").performScrollTo().assertIsEnabled()

        uncertainSave = true
        compose.onNodeWithText("Chưa xác nhận được kết quả lưu").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("edit_profile_escape")
            .performScrollTo()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, forceCloseCalls)
    }

    @Test
    fun changePasswordSupportsImeNavigationAndUncertainEscapeHatch() {
        var current by mutableStateOf("")
        var replacement by mutableStateOf("")
        var confirm by mutableStateOf("")
        var uncertain by mutableStateOf(false)
        var backCalls by mutableIntStateOf(0)
        var submitCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        ChangePasswordContent(
                            current = current,
                            replacement = replacement,
                            confirm = confirm,
                            busy = false,
                            uncertain = uncertain,
                            error = if (uncertain) "Chưa xác nhận được kết quả. Hãy đăng nhập lại bằng mật khẩu mới để kiểm tra." else null,
                            onCurrentChange = { current = it },
                            onReplacementChange = { replacement = it },
                            onConfirmChange = { confirm = it },
                            onBack = { backCalls++ },
                            onResetUncertain = { uncertain = false },
                            onSubmit = { submitCalls++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("change_pw_current").performTextInput("Local-demo-2026!")
        compose.onNodeWithTag("change_pw_current").performImeAction()
        compose.onNodeWithTag("change_pw_new").assertIsFocused()
        compose.onNodeWithTag("change_pw_new").performTextInput("NewStrong-2026!")
        compose.onNodeWithText("Mạnh").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("change_pw_new").performScrollTo().performImeAction()
        compose.onNodeWithTag("change_pw_confirm").assertIsFocused()
        compose.onNodeWithTag("change_pw_confirm").performTextInput("NewStrong-2026!")
        compose.onNodeWithTag("change_pw_confirm").performImeAction()
        assertEquals(1, submitCalls)

        uncertain = true
        compose.onNodeWithText("Chưa xác nhận được kết quả").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("change_pw_escape").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, backCalls)
    }

    @Test
    fun deleteAccountUsesFullRowToggleDestructiveButtonAndStatusHidesDeadBackButton() {
        var step by mutableStateOf(0)
        var confirmed by mutableStateOf(false)
        var password by mutableStateOf("")
        var status by mutableStateOf<String?>(null)
        var failureCode by mutableStateOf<String?>("PERMISSION_DENIED")
        var receiptAccepted by mutableStateOf(false)
        var resubmitBusy by mutableStateOf(false)
        var completeCalls by mutableIntStateOf(0)

        compose.setContent {
            val baseDensity = LocalDensity.current
            FallenTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        if (step == 0) {
                            DeleteAccountContent(
                                days = 30,
                                confirmed = confirmed,
                                busy = false,
                                error = null,
                                onConfirmedChange = { confirmed = it },
                                onRetry = {},
                                onBack = {},
                            ) {
                                DeletionConfirmContent(
                                    hasPassword = true,
                                    googleAvailable = false,
                                    password = password,
                                    busy = false,
                                    onPasswordChange = { password = it },
                                    onSubmit = { step = 1 },
                                )
                            }
                        } else {
                            DeletionStatusContent(
                                status = status,
                                failureCode = failureCode,
                                receiptAccepted = receiptAccepted,
                                sameUser = true,
                                busy = resubmitBusy,
                                error = if (failureCode != null) "Chưa lấy được trạng thái xóa. Hãy thử lại." else null,
                                onComplete = { completeCalls++ },
                                onReload = {},
                            ) {
                                DeletionConfirmContent(
                                    hasPassword = true,
                                    googleAvailable = false,
                                    password = "Local-demo-2026!",
                                    busy = resubmitBusy,
                                    onPasswordChange = {},
                                    onSubmit = {
                                        receiptAccepted = true
                                        failureCode = null
                                        status = "COMPLETE"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Hành động không thể hoàn tác").assertIsDisplayed()
        compose.onNodeWithTag("delete_confirm_row").performScrollTo().assertHeightIsAtLeast(56.dp)
        compose.onNodeWithText("Tôi xác nhận muốn xóa tài khoản.").performClick()
        assertTrue(confirmed)

        compose.onNodeWithTag("delete_pw_input").performScrollTo().performTextInput("Local-demo-2026!")
        // The keyboard resizes the page while it slides in, so a tap aimed before that would miss the button.
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("delete_submit_button").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()

        compose.onNodeWithContentDescription("Quay lại").assertDoesNotExist()
        compose.onNodeWithText("Cần xác thực lại để gửi yêu cầu").performScrollTo().assertIsDisplayed()

        resubmitBusy = true
        compose.onNodeWithTag("delete_submit_button").performScrollTo().assertIsNotEnabled()

        resubmitBusy = false
        compose.onNodeWithTag("delete_submit_button").performScrollTo().performClick()
        compose.onNodeWithTag("deletion_done_button").performScrollTo().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, completeCalls)
    }
}
