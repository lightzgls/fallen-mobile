package com.fallen.presentation.features.account

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

private enum class ProfilePage { PROFILE, EDIT, PASSWORD, DELETE }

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
    if (page == ProfilePage.EDIT && current != null) {
        EditProfileScreen(current, store, avatars, backToProfile) {
            backToProfile()
            notice = "Đã lưu hồ sơ."
            reload++
        }
        return
    }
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

    AccountPage("Tài khoản & bảo mật", onBack) {
        AccountError(error)
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (current == null) {
            if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else AccountButton("Thử lại") { reload++ }
        } else {
            FallenCard(color = Tint) {
                ProfileAvatar(current)
                Text(current.displayName, style = MaterialTheme.typography.headlineMedium)
                Text(store.email, color = Muted)
                AccountButton("Sửa hồ sơ") { page = ProfilePage.EDIT }
            }
            SectionHeading("Bảo mật")
            if (store.hasPassword) {
                OutlineButton("Đổi mật khẩu", onClick = { page = ProfilePage.PASSWORD })
            } else {
                Text("Bạn đang đăng nhập bằng Google.")
            }
            OutlineButton("Xóa tài khoản", onClick = { page = ProfilePage.DELETE })
        }
        OutlineButton("Đăng xuất", onClick = { scope.launch { store.signOut(context) } })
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
        PasswordField("Mật khẩu mới", replacement, !busy && !uncertain) { replacement = it }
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
