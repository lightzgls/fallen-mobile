package com.fallen.presentation.features.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.model.DeletionReceipt
import com.fallen.domain.port.AccountDeletionRepository
import com.fallen.domain.port.AccountRepository
import com.fallen.domain.port.AvatarRepository
import com.fallen.domain.port.DeletionReceiptStore
import com.fallen.platform.auth.GoogleCredentials
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.CenterLoading
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Radius
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class ProfilePage { PROFILE, PASSWORD, DELETE }

@Composable
internal fun ProfileScreen(
    store: AccountRepository,
    avatars: AvatarRepository,
    deletion: AccountDeletionRepository,
    receipts: DeletionReceiptStore,
    onTracking: (DeletionReceipt) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<AccountProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf(ProfilePage.PROFILE) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var cancelEditRequest by remember { mutableIntStateOf(0) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(reload) {
        error = null
        try {
            store.ensureProfile()
            profile = store.profile()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = accountError(failure, fallback = "Chưa tải được hồ sơ.")
        }
    }

    val backToProfile = { page = ProfilePage.PROFILE }
    if (page == ProfilePage.PASSWORD) {
        ChangePasswordScreen(store, onBack = backToProfile) {
            backToProfile()
            notice = "Đã đổi mật khẩu."
        }
        return
    }
    if (page == ProfilePage.DELETE) {
        DeleteAccountScreen(store, deletion, receipts, backToProfile, onTracking)
        return
    }

    ProfileContent(
        profile = profile,
        email = store.email,
        hasPassword = store.hasPassword,
        hasGoogle = store.hasGoogle,
        editing = editing,
        error = error,
        notice = notice,
        onBack = { if (editing) cancelEditRequest++ else onBack() },
        onRetry = { reload++ },
        onStartEdit = {
            notice = null
            editing = true
        },
        onChangePassword = { page = ProfilePage.PASSWORD },
        onRequestSignOut = { confirmSignOut = true },
        onRequestDelete = { page = ProfilePage.DELETE },
    ) { current ->
        EditProfileCard(
            initial = current,
            account = store,
            avatars = avatars,
            cancelRequest = cancelEditRequest,
            onCancel = { editing = false },
            onSaved = {
                editing = false
                notice = "Đã lưu hồ sơ."
                reload++
            },
            onForceClose = {
                editing = false
                reload++
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.dang_xuat_question)) },
            text = { Text(stringResource(R.string.ban_muon_dang_xuat_khoi_fallen_question)) },
            dismissButton = {
                TextButton(
                    onClick = { confirmSignOut = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.huy)) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        scope.launch {
                            store.signOut()
                            GoogleCredentials.clear(context)
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.dang_xuat), color = Danger) }
            },
        )
    }
}

@Composable
internal fun ProfileContent(
    profile: AccountProfile?,
    email: String,
    hasPassword: Boolean,
    hasGoogle: Boolean,
    editing: Boolean,
    error: String?,
    notice: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartEdit: () -> Unit,
    onChangePassword: () -> Unit,
    onRequestSignOut: () -> Unit,
    onRequestDelete: () -> Unit,
    editCard: @Composable (AccountProfile) -> Unit,
) {
    AccountPage("Hồ sơ", onBack) {
        if (profile == null && email.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatar(email.substringBefore('@'), null, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.da_dang_nhap), color = Muted, style = MaterialTheme.typography.labelMedium)
                    Text(email, color = Ink, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        error?.let { ErrorText(it, retry = if (profile == null) onRetry else null) }
        notice?.let { StatusBanner(message = it, tone = StatusTone.SUCCESS) }
        if (profile == null) {
            if (error == null) {
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        } else if (editing) {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("edit_profile_card"),
                shape = Radius,
                color = White,
                border = BorderStroke(1.dp, Rule),
            ) {
                Column(Modifier.padding(20.dp)) {
                    editCard(profile)
                }
            }
        } else {
            FallenCard(color = Tint) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(profile.displayName, profile.avatarUrl, Modifier.size(68.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            profile.displayName,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (email.isNotBlank()) {
                            Text(
                                email,
                                color = Muted,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onStartEdit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_edit_button"),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, Rule),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = White,
                        contentColor = Primary,
                    ),
                ) {
                    FallenIcon(AppIcon.Edit, Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.sua_ho_so))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading("Tài khoản và bảo mật")
            Surface(Modifier.fillMaxWidth(), shape = Radius, color = White) {
                Column {
                    val methods = listOfNotNull(
                        "Email và mật khẩu".takeIf { hasPassword },
                        "Google".takeIf { hasGoogle },
                    )
                    if (methods.isNotEmpty()) {
                        AccountRow(
                            icon = AppIcon.Mail,
                            title = "Phương thức đăng nhập",
                            subtitle = methods.joinToString(" · "),
                            enabled = !editing,
                        )
                        HorizontalDivider(color = Rule)
                    }
                    if (hasPassword) {
                        AccountRow(
                            icon = AppIcon.Lock,
                            title = "Đổi mật khẩu",
                            enabled = !editing,
                            modifier = Modifier.testTag("profile_change_password"),
                            onClick = onChangePassword,
                        )
                        HorizontalDivider(color = Rule)
                    }
                    AccountRow(
                        icon = AppIcon.LogOut,
                        title = "Đăng xuất",
                        enabled = !editing,
                        modifier = Modifier.testTag("profile_sign_out"),
                        onClick = onRequestSignOut,
                    )
                }
            }
        }
        if (profile != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = Rule)
                TextButton(
                    onClick = onRequestDelete,
                    enabled = !editing,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("profile_delete_account"),
                ) {
                    val color = if (editing) Ink.copy(alpha = 0.38f) else Danger
                    FallenIcon(AppIcon.Trash, Modifier.size(18.dp), tint = color)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.xoa_tai_khoan), color = color)
                }
            }
        }
    }
}

@Composable
private fun AccountRow(
    icon: AppIcon,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(action)
            .alpha(contentAlpha)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FallenIcon(icon, Modifier.size(20.dp), tint = Primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Ink, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (onClick != null) FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
    }
}

@Composable
private fun ChangePasswordScreen(store: AccountRepository, onBack: () -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var uncertain by rememberSaveable { mutableStateOf(false) }

    fun submitChange() {
        if (busy || uncertain || current.isEmpty() || replacement.length < 6 || confirm != replacement) return
        busy = true
        error = null
        scope.launch {
            try {
                store.changePassword(current, replacement)
                onChanged()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = accountError(failure)
                if (failure is LearningException && failure.code == "PASSWORD_UPDATE_UNKNOWN") {
                    uncertain = true
                    current = ""
                    replacement = ""
                    confirm = ""
                }
            } finally {
                busy = false
            }
        }
    }

    ChangePasswordContent(
        current = current,
        replacement = replacement,
        confirm = confirm,
        busy = busy,
        uncertain = uncertain,
        error = error,
        onCurrentChange = { current = it },
        onReplacementChange = { replacement = it },
        onConfirmChange = { confirm = it },
        onBack = { if (!busy) onBack() },
        onResetUncertain = {
            uncertain = false
            error = null
        },
        onSubmit = ::submitChange,
    )
}

@Composable
internal fun ChangePasswordContent(
    current: String,
    replacement: String,
    confirm: String,
    busy: Boolean,
    uncertain: Boolean,
    error: String?,
    onCurrentChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onBack: () -> Unit,
    onResetUncertain: () -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val replacementFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val canEdit = !busy && !uncertain
    val mismatchError = if (confirm.isNotEmpty() && confirm != replacement) "Mật khẩu nhập lại chưa khớp." else null
    val canSave = canEdit && current.isNotEmpty() && replacement.length >= 6 && confirm == replacement

    AccountPage("Đổi mật khẩu", onBack) {
        Text(
            stringResource(R.string.nhap_mat_khau_hien_tai_de),
            color = Muted,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (uncertain) {
            StatusBanner(
                title = "Chưa xác nhận được kết quả",
                message = error ?: "Đăng nhập lại bằng mật khẩu mới để kiểm tra.",
                tone = StatusTone.WARNING,
            )
        } else if (error != null) {
            ErrorText(error)
        }
        FallenPasswordField(
            label = "Mật khẩu hiện tại",
            value = current,
            enabled = canEdit,
            visibilityKey = "change_current",
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { replacementFocus.requestFocus() }),
            inputTag = "change_pw_current",
            toggleTag = "change_pw_current_toggle",
            onChange = onCurrentChange,
        )
        FallenPasswordField(
            label = "Mật khẩu mới",
            value = replacement,
            enabled = canEdit,
            modifier = Modifier.focusRequester(replacementFocus),
            visibilityKey = "change_new",
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { confirmFocus.requestFocus() }),
            inputTag = "change_pw_new",
            toggleTag = "change_pw_new_toggle",
            onChange = onReplacementChange,
        )
        PasswordStrengthMeter(replacement)
        FallenPasswordField(
            label = "Nhập lại mật khẩu mới",
            value = confirm,
            enabled = canEdit,
            modifier = Modifier.focusRequester(confirmFocus),
            visibilityKey = "change_confirm",
            error = mismatchError,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    if (canSave) onSubmit()
                },
            ),
            inputTag = "change_pw_confirm",
            toggleTag = "change_pw_confirm_toggle",
            onChange = onConfirmChange,
        )
        if (uncertain) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(
                    label = "Quay lại hồ sơ",
                    modifier = Modifier.testTag("change_pw_escape"),
                    onClick = onBack,
                )
                OutlineButton(
                    label = "Nhập lại để thử lần nữa",
                    modifier = Modifier.testTag("change_pw_retry_unlock"),
                    onClick = onResetUncertain,
                )
            }
        } else {
            AccountButton(
                label = "Lưu mật khẩu",
                enabled = canSave,
                loading = busy,
                modifier = Modifier.testTag("change_pw_submit"),
                onClick = onSubmit,
            )
        }
    }
}
