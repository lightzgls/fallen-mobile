package com.fallen.presentation.features.account

import androidx.compose.foundation.layout.fillMaxWidth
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
    SIGN_IN("Gặp lại một từ. Nhớ thêm một chút."),
    REGISTER("Bắt đầu với fallEN"),
    RESET("Lấy lại mật khẩu"),
    CHECK_EMAIL("Mở hộp thư của bạn"),
}

@Composable
internal fun SignInScreen(store: AccountStore, initializing: Boolean, complete: suspend (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val googleClientId = stringResource(R.string.google_web_client_id)
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(AuthPage.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun navigate(target: AuthPage) {
        page = target
        password = ""
        error = null
    }

    fun back() {
        if (busy) return
        if (initializing || page == AuthPage.SIGN_IN) onClose() else navigate(AuthPage.SIGN_IN)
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
        store.ensureProfile(name.trim().takeIf { page == AuthPage.REGISTER && it.isNotEmpty() })
        password = ""
        store.uid?.let { complete(it) }
    }

    AccountPage(if (initializing) "Thiết lập hồ sơ" else page.title, ::back) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AccountError(error)
        if (initializing) {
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
            if (page == AuthPage.REGISTER) {
                OutlinedTextField(
                    name, { name = it.take(50) }, Modifier.fillMaxWidth(), enabled = !busy,
                    label = { Text("Tên hiển thị") }, singleLine = true,
                )
            }
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            if (page != AuthPage.RESET) PasswordField("Mật khẩu", password, !busy) { password = it }
            when (page) {
                AuthPage.RESET -> AccountButton("Gửi liên kết", !busy && email.isNotBlank()) {
                    submit {
                        store.resetPassword(email.trim())
                        navigate(AuthPage.CHECK_EMAIL)
                    }
                }
                AuthPage.REGISTER -> AccountButton(
                    "Tạo tài khoản", !busy && name.isNotBlank() && email.isNotBlank() && password.length >= 6,
                ) {
                    submit {
                        store.register(email.trim(), password)
                        finish()
                    }
                }
                else -> {
                    TextButton({ navigate(AuthPage.RESET) }, enabled = !busy) { Text("Quên mật khẩu?") }
                    AccountButton("Đăng nhập", !busy && email.isNotBlank() && password.isNotEmpty()) {
                        submit {
                            store.signIn(email.trim(), password)
                            finish()
                        }
                    }
                }
            }
            if (page == AuthPage.SIGN_IN || page == AuthPage.REGISTER) {
                if (googleClientId.isNotBlank()) {
                    OutlinedButton(
                        {
                            submit {
                                store.signInWithGoogle(context, googleClientId)
                                finish()
                            }
                        },
                        Modifier.fillMaxWidth(), enabled = !busy,
                    ) { Text("Tiếp tục với Google") }
                }
                val other = if (page == AuthPage.SIGN_IN) AuthPage.REGISTER else AuthPage.SIGN_IN
                TextButton({ navigate(other) }, enabled = !busy) {
                    Text(if (other == AuthPage.REGISTER) "Đăng ký" else "Đăng nhập")
                }
            }
        }
    }
}
