package com.fallen.presentation.features.account

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.Green
import com.fallen.presentation.components.Header
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Warning
import com.fallen.presentation.theme.White
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException

internal enum class PasswordStrengthLevel(val label: String, val segments: Int) {
    EMPTY("", 0),
    TOO_SHORT("Chưa đủ độ dài", 1),
    FAIR("Trung bình", 2),
    GOOD("Khá mạnh", 3),
    STRONG("Mạnh", 4),
}

internal data class PasswordStrength(
    val level: PasswordStrengthLevel,
    val hasMinLength: Boolean,
    val hasUpperAndLower: Boolean,
    val hasDigitOrSymbol: Boolean,
)

internal fun evaluatePasswordStrength(password: String): PasswordStrength {
    val hasMinLength = password.length >= 6
    val hasUpperAndLower = password.any { it.isUpperCase() } && password.any { it.isLowerCase() }
    val hasDigitOrSymbol = password.any { !it.isLetter() && !it.isWhitespace() }
    val level = when {
        password.isEmpty() -> PasswordStrengthLevel.EMPTY
        !hasMinLength -> PasswordStrengthLevel.TOO_SHORT
        password.length >= 10 && hasUpperAndLower && hasDigitOrSymbol -> PasswordStrengthLevel.STRONG
        (password.length >= 8 && (hasUpperAndLower || hasDigitOrSymbol)) ||
            (hasUpperAndLower && hasDigitOrSymbol) -> PasswordStrengthLevel.GOOD
        else -> PasswordStrengthLevel.FAIR
    }
    return PasswordStrength(
        level = level,
        hasMinLength = hasMinLength,
        hasUpperAndLower = hasUpperAndLower,
        hasDigitOrSymbol = hasDigitOrSymbol,
    )
}

@Composable
internal fun AccountPage(
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    Surface(Modifier.fillMaxSize(), color = Paper) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            Header(title, back = onBack, compact = true)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun AccountButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    ActionButton(label, modifier = modifier, enabled = enabled, loading = loading, onClick = onClick)
}

@Composable
internal fun accountFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = White,
        unfocusedContainerColor = White,
        disabledContainerColor = SurfaceLow,
        errorContainerColor = White,
        focusedBorderColor = Primary,
        unfocusedBorderColor = colors.outline,
        disabledBorderColor = Rule,
        errorBorderColor = Danger,
    )
}

@Composable
internal fun AccountTextField(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: AppIcon? = null,
    placeholder: String? = null,
    error: String? = null,
    supportingText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    autoCorrectEnabled: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    inputTag: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().then(if (inputTag != null) Modifier.testTag(inputTag) else Modifier),
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = Muted) } },
        leadingIcon = leadingIcon?.let { { FallenIcon(it, Modifier.size(20.dp)) } },
        singleLine = true,
        isError = error != null,
        supportingText = fieldSupportingContent(error, supportingText),
        shape = MaterialTheme.shapes.medium,
        colors = accountFieldColors(),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            autoCorrectEnabled = autoCorrectEnabled,
            imeAction = imeAction,
        ),
        keyboardActions = keyboardActions,
    )
}

@Composable
internal fun FallenPasswordField(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    visibilityKey: Any = label,
    error: String? = null,
    supportingText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    inputTag: String? = null,
    toggleTag: String? = null,
    onChange: (String) -> Unit,
) {
    var visible by remember(visibilityKey) { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().then(if (inputTag != null) Modifier.testTag(inputTag) else Modifier),
        enabled = enabled,
        label = { Text(label) },
        leadingIcon = { FallenIcon(AppIcon.Lock, Modifier.size(20.dp)) },
        trailingIcon = {
            IconButton(
                onClick = { visible = !visible },
                enabled = enabled,
                modifier = Modifier.size(48.dp).then(if (toggleTag != null) Modifier.testTag(toggleTag) else Modifier),
            ) {
                FallenIcon(
                    if (visible) AppIcon.EyeOff else AppIcon.Eye,
                    Modifier.size(20.dp),
                    description = if (visible) "Ẩn $label" else "Hiện $label",
                )
            }
        },
        singleLine = true,
        isError = error != null,
        supportingText = fieldSupportingContent(error, supportingText),
        shape = MaterialTheme.shapes.medium,
        colors = accountFieldColors(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        keyboardActions = keyboardActions,
    )
}

private fun fieldSupportingContent(error: String?, supportingText: String?): (@Composable () -> Unit)? = when {
    error != null -> {
        {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FallenIcon(AppIcon.Warning, Modifier.size(14.dp), tint = Danger)
                Text(error)
            }
        }
    }
    supportingText != null -> {
        { Text(supportingText) }
    }
    else -> null
}

@Composable
internal fun PasswordStrengthMeter(
    password: String,
    modifier: Modifier = Modifier,
) {
    val strength = remember(password) { evaluatePasswordStrength(password) }
    val activeColor: Color = when (strength.level) {
        PasswordStrengthLevel.EMPTY -> Rule
        PasswordStrengthLevel.TOO_SHORT -> Danger
        PasswordStrengthLevel.FAIR -> Warning
        PasswordStrengthLevel.GOOD -> Primary
        PasswordStrengthLevel.STRONG -> Green
    }
    Surface(
        modifier = modifier.fillMaxWidth().testTag("password_strength_meter"),
        shape = MaterialTheme.shapes.medium,
        color = SurfaceLow,
        border = BorderStroke(1.dp, Rule),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.do_manh_mat_khau), color = Ink, style = MaterialTheme.typography.labelLarge)
                if (strength.level != PasswordStrengthLevel.EMPTY) {
                    Text(
                        strength.level.label,
                        color = activeColor,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.testTag("password_strength_label"),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (segment in 1..4) {
                    val filled = segment <= strength.level.segments
                    Box(
                        Modifier.weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (filled) activeColor else Rule),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StrengthCriterionRow("Ít nhất 6 ký tự (bắt buộc)", strength.hasMinLength)
                StrengthCriterionRow("Kết hợp chữ hoa và chữ thường", strength.hasUpperAndLower)
                StrengthCriterionRow("Thêm chữ số hoặc ký tự đặc biệt", strength.hasDigitOrSymbol)
            }
        }
    }
}

@Composable
private fun StrengthCriterionRow(label: String, satisfied: Boolean) {
    val tint = if (satisfied) Green else Muted
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FallenIcon(
            if (satisfied) AppIcon.Check else AppIcon.Info,
            Modifier.size(14.dp),
            tint = tint,
        )
        Text(
            label,
            color = if (satisfied) Ink else Muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun AccountError(message: String?, retry: (() -> Unit)? = null) {
    message?.let { ErrorText(it, retry) }
}

internal fun accountError(error: Exception, fallback: String = "Chưa hoàn tất thao tác. Hãy thử lại."): String {
    if (error is FirebaseNetworkException) return "Chưa thể kết nối. Hãy thử lại."
    val code = when (error) {
        is FirebaseAuthException -> error.errorCode
        is LearningException -> error.code
        else -> null
    }
    return when (code) {
        "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "Email này đã có tài khoản. Hãy đăng nhập."
        "ERROR_WEAK_PASSWORD" -> "Mật khẩu quá yếu. Hãy dùng ít nhất 6 ký tự, ưu tiên kết hợp chữ hoa, chữ thường và chữ số."
        "ERROR_INVALID_EMAIL" -> "Hãy kiểm tra lại địa chỉ email."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND", "INVALID_CREDENTIAL" ->
            "Thông tin đăng nhập chưa đúng. Hãy thử lại."
        "NO_GOOGLE_ACCOUNT" -> "Máy chưa có tài khoản Google. Hãy thêm tài khoản trong Cài đặt hoặc đăng nhập bằng email."
        "ERROR_TOO_MANY_REQUESTS", "RATE_LIMITED" -> "Bạn đã thử nhiều lần. Hãy thử lại sau."
        "ACCOUNT_DELETING" -> "Tài khoản đang được xóa."
        "PROFILE_PENDING" -> "Hồ sơ chưa sẵn sàng. Hãy thử lại."
        "AVATAR_TYPE" -> "Hãy chọn ảnh JPEG, PNG hoặc WebP."
        "AVATAR_SIZE" -> "Ảnh đại diện cần nhỏ hơn hoặc bằng 5 MB."
        "AVATAR_UNAVAILABLE" -> "Chưa thể sử dụng ảnh này. Hãy chọn lại."
        "PASSWORD_UPDATE_UNKNOWN" -> "Chưa xác nhận được kết quả. Hãy đăng nhập lại bằng mật khẩu mới để kiểm tra."
        "ERROR_REQUIRES_RECENT_LOGIN", "REAUTH_REQUIRED" -> "Hãy xác thực lại để tiếp tục."
        else -> fallback
    }
}
