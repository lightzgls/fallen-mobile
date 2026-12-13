package com.fallen.presentation.features.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.fallen.R
import com.fallen.data.store.AccountStore
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Green
import com.fallen.presentation.components.Ink
import com.fallen.presentation.components.Muted
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.Paper
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.components.SuccessSurface
import com.fallen.presentation.components.Tint
import com.fallen.presentation.components.White
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal enum class AuthPage(val title: String) {
    SIGN_IN("Đăng nhập"),
    REGISTER("Tạo tài khoản"),
    RESET("Lấy lại mật khẩu"),
    VERIFY("Xác nhận email"),
    CHECK_EMAIL("Mở hộp thư của bạn"),
}

internal enum class AuthBusyAction { NONE, PRIMARY, GOOGLE, RESEND, SKIP }

@Composable
internal fun SignInScreen(
    store: AccountStore,
    initializing: Boolean,
    guestProgress: String? = null,
    complete: suspend (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val googleClientId = stringResource(R.string.google_web_client_id)
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(AuthPage.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    var verificationSent by rememberSaveable { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf(AuthBusyAction.NONE) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }

    fun navigate(target: AuthPage) {
        page = target
        password = ""
        confirmation = ""
        attempted = false
        error = null
    }

    fun back() {
        if (busyAction != AuthBusyAction.NONE) return
        if (initializing || page == AuthPage.SIGN_IN || page == AuthPage.REGISTER) onClose() else navigate(AuthPage.SIGN_IN)
    }

    fun submit(kind: AuthBusyAction, action: suspend () -> Unit) {
        busyAction = kind
        error = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: GetCredentialCancellationException) {
            } catch (failure: Exception) {
                errorCode = when (failure) {
                    is com.google.firebase.auth.FirebaseAuthException -> failure.errorCode
                    is com.fallen.core.errors.LearningException -> failure.code
                    else -> null
                }
                error = accountError(failure)
            } finally {
                busyAction = AuthBusyAction.NONE
            }
        }
    }

    suspend fun finish() {
        store.ensureProfile(name.trim().takeIf { page in setOf(AuthPage.REGISTER, AuthPage.VERIFY) && it.isNotEmpty() })
        password = ""
        store.uid?.let { complete(it) }
    }

    fun submitReset() {
        val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
        attempted = true
        if (!validEmail) return
        submit(AuthBusyAction.PRIMARY) {
            store.resetPassword(email.trim())
            navigate(AuthPage.CHECK_EMAIL)
        }
    }

    fun submitRegister() {
        val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
        attempted = true
        if (!validEmail || password.length < 6 || confirmation != password) return
        submit(AuthBusyAction.PRIMARY) {
            store.register(email.trim(), password)
            navigate(AuthPage.VERIFY)
            store.sendEmailVerification()
            verificationSent = true
        }
    }

    fun submitSignIn() {
        val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
        attempted = true
        if (!validEmail || password.isEmpty()) return
        submit(AuthBusyAction.PRIMARY) {
            store.signIn(email.trim(), password)
            finish()
        }
    }

    SignInContent(
        page = page,
        initializing = initializing,
        accountEmail = store.email,
        email = email,
        password = password,
        confirmation = confirmation,
        name = name,
        attempted = attempted,
        verificationSent = verificationSent,
        busyAction = busyAction,
        error = error,
        errorCode = errorCode,
        guestProgress = guestProgress,
        googleAvailable = googleClientId.isNotBlank(),
        onEmailChange = {
            email = it
            error = null
        },
        onPasswordChange = {
            password = it
            error = null
        },
        onConfirmationChange = { confirmation = it },
        onNameChange = { name = it.take(50) },
        onNavigate = ::navigate,
        onSubmitSignIn = ::submitSignIn,
        onSubmitRegister = ::submitRegister,
        onSubmitReset = ::submitReset,
        onSignInWithGoogle = {
            submit(AuthBusyAction.GOOGLE) {
                store.signInWithGoogle(context, googleClientId)
                finish()
            }
        },
        onCheckVerified = {
            submit(AuthBusyAction.PRIMARY) {
                if (store.reloadEmailVerification()) finish()
                else {
                    errorCode = null
                    error = "Email chưa được xác nhận. Hãy mở liên kết và thử lại."
                }
            }
        },
        onSendVerification = {
            submit(AuthBusyAction.RESEND) {
                store.sendEmailVerification()
                verificationSent = true
            }
        },
        onSkipVerify = { submit(AuthBusyAction.SKIP) { finish() } },
        onRetryInit = { submit(AuthBusyAction.PRIMARY) { finish() } },
        onBack = ::back,
        onClose = onClose,
    )
}

@Composable
internal fun SignInContent(
    page: AuthPage,
    initializing: Boolean,
    accountEmail: String,
    email: String,
    password: String,
    confirmation: String,
    name: String,
    attempted: Boolean,
    verificationSent: Boolean,
    busyAction: AuthBusyAction,
    error: String?,
    errorCode: String? = null,
    guestProgress: String?,
    googleAvailable: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmationChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onNavigate: (AuthPage) -> Unit,
    onSubmitSignIn: () -> Unit,
    onSubmitRegister: () -> Unit,
    onSubmitReset: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onCheckVerified: () -> Unit,
    onSendVerification: () -> Unit,
    onSkipVerify: () -> Unit,
    onRetryInit: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val busy = busyAction != AuthBusyAction.NONE
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val passwordFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }

    AccountPage(if (initializing && page != AuthPage.VERIFY) "Thiết lập hồ sơ" else page.title, onBack) {
        val fieldError = if (!initializing && page in listOf(AuthPage.SIGN_IN, AuthPage.RESET, AuthPage.REGISTER)) error else null
        val addressIssue = when (errorCode) {
            "ERROR_INVALID_EMAIL", "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> fieldError
            else -> null
        }
        val weakPassword = fieldError.takeIf { errorCode == "ERROR_WEAK_PASSWORD" && page == AuthPage.REGISTER }
        if (addressIssue == null && weakPassword == null) error?.let { ErrorText(it) }
        when {
            page == AuthPage.VERIFY && initializing -> {
                FallenCard(color = White) {
                    Box(
                        Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(Tint),
                        contentAlignment = Alignment.Center,
                    ) {
                        FallenIcon(AppIcon.Mail, Modifier.size(22.dp), tint = Primary)
                    }
                    Text(
                        if (verificationSent) "Mở liên kết xác nhận đã gửi đến $accountEmail."
                        else "Gửi liên kết xác nhận đến $accountEmail.",
                        color = Ink,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (verificationSent) {
                        StatusBanner(
                            message = "Hãy kiểm tra hộp thư đến hoặc thư rác rồi nhấn nút bên dưới sau khi xác nhận.",
                            tone = StatusTone.INFO,
                        )
                    }
                    AccountButton(
                        label = "Tôi đã xác nhận",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.PRIMARY,
                        onClick = onCheckVerified,
                    )
                    OutlineButton(
                        label = if (verificationSent) "Gửi lại liên kết" else "Gửi liên kết",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.RESEND,
                        onClick = onSendVerification,
                    )
                    TextButton(
                        onClick = onSkipVerify,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Xác nhận sau") }
                }
            }
            initializing -> {
                FallenCard(color = White) {
                    Box(
                        Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(Tint),
                        contentAlignment = Alignment.Center,
                    ) {
                        FallenIcon(AppIcon.User, Modifier.size(22.dp), tint = Primary)
                    }
                    Text("Chuẩn bị hồ sơ và kho từ của bạn.", color = Ink, style = MaterialTheme.typography.bodyLarge)
                    AccountButton(
                        label = "Thử lại",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.PRIMARY,
                        onClick = onRetryInit,
                    )
                }
            }
            page == AuthPage.CHECK_EMAIL -> {
                FallenCard(color = White) {
                    Box(
                        Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(SuccessSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        FallenIcon(AppIcon.Mail, Modifier.size(22.dp), tint = Green)
                    }
                    Text(
                        "Nếu email $email có tài khoản, bạn sẽ nhận được liên kết đặt lại mật khẩu.",
                        color = Ink,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    AccountButton(
                        label = "Về đăng nhập",
                        enabled = !busy,
                        onClick = { onNavigate(AuthPage.SIGN_IN) },
                    )
                }
            }
            else -> {
                val registering = page == AuthPage.REGISTER
                val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
                val emailError = if (attempted && !validEmail) "Nhập địa chỉ email hợp lệ." else null
                if (guestProgress != null && page != AuthPage.RESET) {
                    Row(
                        Modifier.fillMaxWidth().background(Tint, MaterialTheme.shapes.medium).padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FallenIcon(AppIcon.Bookmark, Modifier.size(24.dp), tint = Primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(guestProgress, color = Ink, style = MaterialTheme.typography.titleMedium)
                            Text("Đồng bộ tiến độ này với tài khoản của bạn.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    Text(
                        when (page) {
                            AuthPage.REGISTER -> "Tạo tài khoản để lưu từ và tiếp tục học trên thiết bị khác."
                            AuthPage.RESET -> "Nhập email đăng ký để nhận liên kết đặt lại mật khẩu."
                            else -> "Đăng nhập để đồng bộ từ đã lưu và tiến độ học."
                        },
                        color = Muted,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                AccountTextField(
                    label = "Email",
                    value = email,
                    enabled = !busy,
                    leadingIcon = AppIcon.Mail,
                    placeholder = "ten@example.com",
                    error = emailError ?: addressIssue,
                    keyboardType = KeyboardType.Email,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = if (page == AuthPage.RESET) ImeAction.Done else ImeAction.Next,
                    keyboardActions = KeyboardActions(
                        onNext = { passwordFocus.requestFocus() },
                        onDone = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onSubmitReset()
                        },
                    ),
                    inputTag = "auth_email_input",
                    onChange = onEmailChange,
                )
                if (page != AuthPage.RESET) {
                    val passwordError = if (attempted && (password.isEmpty() || (registering && password.length < 6))) {
                        if (registering) "Mật khẩu cần ít nhất 6 ký tự." else "Nhập mật khẩu."
                    } else null
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FallenPasswordField(
                            label = "Mật khẩu",
                            value = password,
                            enabled = !busy,
                            modifier = Modifier.focusRequester(passwordFocus),
                            visibilityKey = page to "password",
                            error = passwordError ?: weakPassword,
                            imeAction = if (registering) ImeAction.Next else ImeAction.Done,
                            keyboardActions = KeyboardActions(
                                onNext = { confirmFocus.requestFocus() },
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    onSubmitSignIn()
                                },
                            ),
                            inputTag = "auth_password_input",
                            toggleTag = "auth_password_toggle",
                            onChange = onPasswordChange,
                        )
                        if (!registering) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                TextButton(
                                    onClick = { onNavigate(AuthPage.RESET) },
                                    enabled = !busy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("auth_forgot_password"),
                                ) { Text("Quên mật khẩu?") }
                            }
                        }
                    }
                }
                if (registering) {
                    PasswordStrengthMeter(password)
                    FallenPasswordField(
                        label = "Nhập lại mật khẩu",
                        value = confirmation,
                        enabled = !busy,
                        modifier = Modifier.focusRequester(confirmFocus),
                        visibilityKey = page to "confirm",
                        error = if (attempted && confirmation != password) "Hai mật khẩu chưa khớp." else null,
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(onNext = { nameFocus.requestFocus() }),
                        inputTag = "auth_confirm_input",
                        toggleTag = "auth_confirm_toggle",
                        onChange = onConfirmationChange,
                    )
                    AccountTextField(
                        label = "Tên hiển thị (tùy chọn)",
                        value = name,
                        enabled = !busy,
                        modifier = Modifier.focusRequester(nameFocus),
                        leadingIcon = AppIcon.User,
                        placeholder = "Tên bạn muốn hiển thị",
                        supportingText = "${name.length}/50",
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Words,
                        autoCorrectEnabled = true,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                                onSubmitRegister()
                            },
                        ),
                        inputTag = "auth_name_input",
                        onChange = { onNameChange(it.take(50)) },
                    )
                }
                when (page) {
                    AuthPage.RESET -> AccountButton(
                        label = "Gửi liên kết",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.PRIMARY,
                        modifier = Modifier.testTag("auth_primary_submit"),
                        onClick = onSubmitReset,
                    )
                    AuthPage.REGISTER -> AccountButton(
                        label = "Tạo tài khoản",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.PRIMARY,
                        modifier = Modifier.testTag("auth_primary_submit"),
                        onClick = onSubmitRegister,
                    )
                    else -> AccountButton(
                        label = "Đăng nhập",
                        enabled = !busy,
                        loading = busyAction == AuthBusyAction.PRIMARY,
                        modifier = Modifier.testTag("auth_primary_submit"),
                        onClick = onSubmitSignIn,
                    )
                }
                if (page == AuthPage.SIGN_IN || page == AuthPage.REGISTER) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (registering) "Đã có tài khoản?" else "Chưa có tài khoản?",
                            color = Muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(
                            onClick = { onNavigate(if (registering) AuthPage.SIGN_IN else AuthPage.REGISTER) },
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auth_switch_mode"),
                        ) { Text(if (registering) "Đăng nhập" else "Đăng ký") }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HorizontalDivider(Modifier.weight(1f), color = Rule)
                        Text("hoặc", color = Muted, style = MaterialTheme.typography.labelMedium)
                        HorizontalDivider(Modifier.weight(1f), color = Rule)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val googleEnabled = !busy && googleAvailable
                        val disabledContent = Muted.copy(alpha = 0.6f)
                        OutlinedButton(
                            onClick = onSignInWithGoogle,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("auth_google_button"),
                            enabled = googleEnabled,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, if (googleEnabled) Rule else Rule.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = White,
                                contentColor = Ink,
                                disabledContainerColor = Paper,
                                disabledContentColor = disabledContent,
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        ) {
                            if (busyAction == AuthBusyAction.GOOGLE) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = Primary, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Đang kết nối Google…",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            } else {
                                Text(
                                    "G",
                                    color = if (googleEnabled) Primary else disabledContent,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Tiếp tục với Google",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                        if (!googleAvailable) {
                            Text(
                                "Đăng nhập Google chưa được kích hoạt trên bản dựng này. Hãy sử dụng email và mật khẩu ở trên.",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            onClick = onClose,
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auth_continue_guest"),
                        ) { Text("Tiếp tục học với tư cách khách") }
                    }
                }
            }
        }
    }
}
