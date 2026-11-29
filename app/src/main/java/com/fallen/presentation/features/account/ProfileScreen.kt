package com.fallen.presentation.features.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.local.DeletionReceipt
import com.fallen.data.local.DeletionReceiptStore
import com.fallen.data.store.AccountDeletionStore
import com.fallen.data.store.AccountProfile
import com.fallen.data.store.AccountStore
import com.fallen.data.store.AvatarStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.fallen.presentation.components.*

private enum class ProfilePage { PROFILE, PASSWORD, DELETE }

@Composable
internal fun ProfileScreen(
    store: AccountStore,
    avatars: AvatarStore,
    deletion: AccountDeletionStore,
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
            error = accountError(failure)
        }
    }

    val backToProfile = { page = ProfilePage.PROFILE }
    val current = profile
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

    AccountPage("Hồ sơ", { if (editing) cancelEditRequest++ else onBack() }) {
        AccountError(error)
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (current == null) {
            if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else AccountButton("Thử lại") { reload++ }
        } else {
            FallenCard(color = Tint) {
                if (editing) {
                    EditProfileCard(current, store, avatars, cancelEditRequest, onCancel = { editing = false }) {
                        editing = false
                        notice = "Đã lưu hồ sơ."
                        reload++
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatar(current.displayName, current.avatarUrl)
                        Column(Modifier.weight(1f)) {
                            Text(current.displayName, color = Ink, style = MaterialTheme.typography.titleMedium)
                            Text(store.email, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = {
                            notice = null
                            editing = true
                        }) {
                            FallenIcon(AppIcon.Edit, Modifier.size(16.dp))
                            Spacer(Modifier.size(5.dp))
                            Text("Sửa hồ sơ")
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading("Tài khoản & bảo mật")
            Surface(Modifier.fillMaxWidth(), shape = Radius, color = White) {
                Column {
                    val methods = listOfNotNull(
                        "Email và mật khẩu".takeIf { store.hasPassword },
                        "Google".takeIf { store.hasGoogle },
                    )
                    if (methods.isNotEmpty()) {
                        AccountRow(AppIcon.Mail, "Phương thức đăng nhập", methods.joinToString(" · "))
                        HorizontalDivider(color = Rule)
                    }
                    if (store.hasPassword) {
                        AccountRow(AppIcon.Lock, "Đổi mật khẩu", enabled = !editing) { page = ProfilePage.PASSWORD }
                        HorizontalDivider(color = Rule)
                    }
                    AccountRow(AppIcon.LogOut, "Đăng xuất", enabled = !editing) { confirmSignOut = true }
                }
            }
        }
        if (current != null) Column {
            HorizontalDivider(color = Rule)
            TextButton(onClick = { page = ProfilePage.DELETE }, enabled = !editing) {
                val color = if (editing) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    else MaterialTheme.colorScheme.error
                FallenIcon(AppIcon.Trash, Modifier.size(18.dp), tint = color)
                Spacer(Modifier.size(8.dp))
                Text("Xóa tài khoản", color = color)
            }
        }
    }
    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Đăng xuất?") },
        text = { Text("Bạn muốn đăng xuất khỏi fallEN trên thiết bị này?") },
        dismissButton = { TextButton({ confirmSignOut = false }) { Text("Hủy") } },
        confirmButton = {
            TextButton({
                confirmSignOut = false
                scope.launch { store.signOut(context) }
            }) { Text("Đăng xuất") }
        },
    )
}

@Composable
private fun AccountRow(
    icon: AppIcon,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    val ink = if (enabled) Ink else Ink.copy(alpha = 0.38f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).then(action).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FallenIcon(icon, Modifier.size(20.dp), tint = if (enabled) Primary else ink)
        Column(Modifier.weight(1f)) {
            Text(title, color = ink, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (onClick != null) FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = ink)
    }
}

@Composable
private fun ChangePasswordScreen(store: AccountStore, onBack: () -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var uncertain by rememberSaveable { mutableStateOf(false) }
    AccountPage("Đổi mật khẩu", { if (!busy) onBack() }) {
        Text("Nhập mật khẩu hiện tại để xác thực tài khoản.")
        PasswordField("Mật khẩu hiện tại", current, !busy && !uncertain) { current = it }
        PasswordField("Mật khẩu mới", replacement, !busy && !uncertain, supportingText = "Ít nhất 6 ký tự.") { replacement = it }
        PasswordField("Nhập lại mật khẩu mới", confirm, !busy && !uncertain) { confirm = it }
        AccountError(if (confirm.isNotEmpty() && confirm != replacement) "Mật khẩu nhập lại chưa khớp." else error)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val canSave = !busy && !uncertain && current.isNotEmpty() && replacement.length >= 6 && confirm == replacement
        AccountButton("Lưu mật khẩu", canSave) {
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
    }
}
