package com.fallen.presentation.features.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.fallen.presentation.components.*

@Composable
internal fun AccountPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize(), color = Paper) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            Header(title, onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                content()
            }
        }
    }
}

@Composable
internal fun AccountButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    ActionButton(label, enabled = enabled, onClick = onClick)
}

@Composable
internal fun PasswordField(
    label: String,
    value: String,
    enabled: Boolean,
    supportingText: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), enabled = enabled,
        label = { Text(label) }, singleLine = true,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Composable
internal fun AccountError(message: String?) {
    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

internal fun accountError(error: Exception): String {
    if (error is FirebaseNetworkException) return "Chưa thể kết nối. Hãy thử lại."
    val code = when (error) {
        is FirebaseAuthException -> error.errorCode
        is LearningException -> error.code
        else -> null
    }
    return when (code) {
        "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "Email này đã có tài khoản. Hãy đăng nhập."
        "ERROR_WEAK_PASSWORD" -> "Mật khẩu chưa đáp ứng yêu cầu."
        "ERROR_INVALID_EMAIL" -> "Hãy kiểm tra lại địa chỉ email."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND", "INVALID_CREDENTIAL" ->
            "Thông tin đăng nhập chưa đúng. Hãy thử lại."
        "ERROR_TOO_MANY_REQUESTS", "RATE_LIMITED" -> "Bạn đã thử nhiều lần. Hãy thử lại sau."
        "ACCOUNT_DELETING" -> "Tài khoản đang được xóa."
        "PROFILE_PENDING" -> "Hồ sơ chưa sẵn sàng. Hãy thử lại."
        "AVATAR_TYPE" -> "Hãy chọn ảnh JPEG, PNG hoặc WebP."
        "AVATAR_SIZE" -> "Ảnh đại diện cần nhỏ hơn hoặc bằng 5 MB."
        "AVATAR_UNAVAILABLE" -> "Chưa thể sử dụng ảnh này. Hãy chọn lại."
        "PASSWORD_UPDATE_UNKNOWN" -> "Chưa xác nhận được kết quả. Hãy đăng nhập lại bằng mật khẩu mới để kiểm tra."
        "ERROR_REQUIRES_RECENT_LOGIN", "REAUTH_REQUIRED" -> "Hãy xác thực lại để tiếp tục."
        else -> "Chưa hoàn tất thao tác. Hãy thử lại."
    }
}
