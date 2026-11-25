package com.fallen.presentation.features.account

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.fallen.R
import com.fallen.data.store.AccountStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class AuthPage(val title: String) {
    SIGN_IN("Đăng nhập"),
    REGISTER("Tạo tài khoản"),
    RESET("Lấy lại mật khẩu"),
    VERIFY("Xác nhận email"),
    CHECK_EMAIL("Mở hộp thư của bạn"),
}

@Composable
internal fun SignInScreen(store: AccountStore, initializing: Boolean, guestProgress: String? = null, complete: suspend (String) -> Unit, onClose: () -> Unit) {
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
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun navigate(target: AuthPage) {
        page = target
        password = ""
        confirmation = ""
        attempted = false
        error = null
    }

    fun back() {
        if (busy) return
        if (initializing || page == AuthPage.SIGN_IN || page == AuthPage.REGISTER) onClose() else navigate(AuthPage.SIGN_IN)
    }

    fun submit(action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: GetCredentialCancellationException) {
            } catch (failure: Exception) {
                error = accountError(failure)
            } finally {
                busy = false
            }
        }
    }

    suspend fun finish() {
        store.ensureProfile(name.trim().takeIf { page in setOf(AuthPage.REGISTER, AuthPage.VERIFY) && it.isNotEmpty() })
        password = ""
        store.uid?.let { complete(it) }
    }

    AccountPage(if (initializing && page != AuthPage.VERIFY) "Thiết lập hồ sơ" else page.title, ::back) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AccountError(error)
        if (page == AuthPage.VERIFY && initializing) {
            FallenIcon(AppIcon.Mail, Modifier.size(36.dp), tint = Primary)
            Text(if (verificationSent) "Mở liên kết xác nhận đã gửi đến ${store.email}." else "Gửi liên kết xác nhận đến ${store.email}.")
            AccountButton("Tôi đã xác nhận", !busy) {
                submit {
                    if (store.reloadEmailVerification()) finish()
                    else error = "Email chưa được xác nhận. Hãy mở liên kết và thử lại."
                }
            }
            TextButton({ submit { store.sendEmailVerification(); verificationSent = true } }, enabled = !busy) {
                Text(if (verificationSent) "Gửi lại liên kết" else "Gửi liên kết")
            }
            TextButton({ submit { finish() } }, enabled = !busy) { Text("Xác nhận sau") }
        } else if (initializing) {
            Text("Chuẩn bị hồ sơ và kho từ của bạn.")
            AccountButton("Thử lại", !busy) { submit { finish() } }
        } else if (page == AuthPage.CHECK_EMAIL) {
            Text("Nếu email $email có tài khoản, bạn sẽ nhận được liên kết đặt lại mật khẩu.")
            AccountButton("Về đăng nhập", !busy) { navigate(AuthPage.SIGN_IN) }
        } else {
            Text(
                when (page) {
                    AuthPage.REGISTER -> "Lưu lại các từ bạn học và tiếp tục mỗi ngày."
                    AuthPage.RESET -> "Nhập email đăng ký để nhận liên kết đặt lại mật khẩu."
                    else -> "Đăng nhập để lưu kho từ và đồng bộ tiến độ."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val registering = page == AuthPage.REGISTER
            val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
            val emailError = attempted && !validEmail
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text("Email") }, singleLine = true,
                leadingIcon = { FallenIcon(AppIcon.Mail) }, isError = emailError,
                supportingText = if (emailError) ({ Text("Nhập địa chỉ email hợp lệ.") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            if (page != AuthPage.RESET) {
                AuthPasswordField("Mật khẩu", password, !busy,
                    if (attempted && (password.isEmpty() || registering && password.length < 6))
                        if (registering) "Mật khẩu cần ít nhất 6 ký tự." else "Nhập mật khẩu."
                    else null, if (registering) "Ít nhất 6 ký tự" else null
                ) { password = it }
            }
            if (registering) {
                AuthPasswordField("Nhập lại mật khẩu", confirmation, !busy,
                    if (attempted && confirmation != password) "Hai mật khẩu chưa khớp." else null
                ) { confirmation = it }
                OutlinedTextField(
                    name, { name = it.take(50) }, Modifier.fillMaxWidth(), enabled = !busy,
                    label = { Text("Tên hiển thị (tùy chọn)") }, singleLine = true,
                    leadingIcon = { FallenIcon(AppIcon.User) },
                )
            }
            when (page) {
                AuthPage.RESET -> AccountButton("Gửi liên kết", !busy) {
                    attempted = true
                    if (!validEmail) return@AccountButton
                    submit {
                        store.resetPassword(email.trim())
                        navigate(AuthPage.CHECK_EMAIL)
                    }
                }
                AuthPage.REGISTER -> AccountButton(
                    "Tạo tài khoản", !busy,
                ) {
                    attempted = true
                    if (!validEmail || password.length < 6 || confirmation != password) return@AccountButton
                    submit {
                        store.register(email.trim(), password)
                        navigate(AuthPage.VERIFY)
                        store.sendEmailVerification()
                        verificationSent = true
                    }
                }
                else -> {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton({ navigate(AuthPage.RESET) }, enabled = !busy) { Text("Quên mật khẩu?") }
                    }
                    AccountButton("Đăng nhập", !busy) {
                        attempted = true
                        if (!validEmail || password.isEmpty()) return@AccountButton
                        submit {
                            store.signIn(email.trim(), password)
                            finish()
                        }
                    }
                }
            }
            if (page == AuthPage.SIGN_IN || page == AuthPage.REGISTER) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (registering) "Đã có tài khoản?" else "Chưa có tài khoản?",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(
                        onClick = { navigate(if (registering) AuthPage.SIGN_IN else AuthPage.REGISTER) },
                        enabled = !busy,
                    ) { Text(if (registering) "Đăng nhập" else "Đăng ký") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        {
                            submit {
                                store.signInWithGoogle(context, googleClientId)
                                finish()
                            }
                        },
                        Modifier.fillMaxWidth(), enabled = !busy && googleClientId.isNotBlank(),
                    ) {
                        Text("G", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(10.dp))
                        Text("Tiếp tục với Google")
                    }
                    if (googleClientId.isBlank()) {
                        Text(
                            "Google chưa khả dụng trên bản này.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
                if (guestProgress != null) {
                    FallenCard(color = Tint) {
                        FallenIcon(AppIcon.Bookmark, tint = Primary)
                        Text(guestProgress, style = MaterialTheme.typography.titleSmall)
                        Text("Đăng nhập để đồng bộ tiến độ học.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton({ onClose() }, enabled = !busy) { Text("Tiếp tục học với tư cách khách") }
                }
            }
        }
    }
}

@Composable
private fun AuthPasswordField(
    label: String,
    value: String,
    enabled: Boolean,
    error: String?,
    hint: String? = null,
    onChange: (String) -> Unit,
) {
    var visible by remember(label) { mutableStateOf(false) }
    val support = error ?: hint
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), enabled = enabled,
        label = { Text(label) }, singleLine = true,
        leadingIcon = { FallenIcon(AppIcon.Lock) },
        trailingIcon = {
            IconButton({ visible = !visible }, enabled = enabled) {
                FallenIcon(if (visible) AppIcon.EyeOff else AppIcon.Eye,
                    description = if (visible) "Ẩn $label" else "Hiện $label")
            }
        },
        isError = error != null,
        supportingText = if (support != null) ({ Text(support) }) else null,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}
