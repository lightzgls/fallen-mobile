package com.fallen.presentation.features.account

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.store.AccountProfile
import com.fallen.data.store.AccountStore
import com.fallen.data.store.AvatarDraft
import com.fallen.data.store.AvatarStore
import com.fallen.presentation.components.Asset
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProfileAvatar(profile: AccountProfile, modifier: Modifier = Modifier.size(56.dp)) {
    Box(
        modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val url = profile.avatarUrl
        if (url != null) {
            Asset(url, Modifier.matchParentSize(), "Ảnh đại diện", ContentScale.Crop)
        } else {
            Text(profile.displayName.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun EditProfileScreen(
    initial: AccountProfile,
    account: AccountStore,
    avatars: AvatarStore,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf(initial) }
    var name by remember { mutableStateOf(initial.displayName) }
    var selected by remember { mutableStateOf<AvatarDraft?>(null) }
    var useDefault by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saveId by remember { mutableStateOf<String?>(null) }
    val dirty = name.trim() != profile.displayName || selected != null || useDefault

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            error = null
            scope.launch {
                try {
                    selected = avatars.read(context.contentResolver, uri)
                    useDefault = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = accountError(failure)
                } finally {
                    busy = false
                }
            }
        }
    }

    AccountPage("Sửa hồ sơ", {
        if (!busy && saveId == null) {
            if (dirty) discard = true else onBack()
        }
    }) {
        ProfileAvatar(if (useDefault) profile.copy(avatarUrl = null) else profile)
        selected?.let { Text("Đã chọn ảnh mới.") }
        OutlinedButton({ pick.launch("image/*") }, enabled = !busy && saveId == null) { Text("Chọn ảnh") }
        if (selected != null || profile.avatarMode != "DEFAULT") {
            TextButton({
                selected = null
                useDefault = profile.avatarMode != "DEFAULT"
            }, enabled = !busy && saveId == null) { Text("Dùng ảnh mặc định") }
        }
        OutlinedTextField(
            name, { name = it.take(50) }, Modifier.fillMaxWidth(), enabled = !busy && saveId == null,
            label = { Text("Tên hiển thị") }, singleLine = true,
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AccountError(error)
        AccountButton(if (saveId == null) "Lưu thay đổi" else "Thử lại", !busy && dirty && name.isNotBlank()) {
            busy = true
            error = null
            scope.launch {
                try {
                    val chosen = selected
                    val assetId = chosen?.let { avatars.upload(it) } ?: profile.avatarAssetId.takeUnless { useDefault }
                    val mode = when {
                        chosen != null -> "CUSTOM"
                        useDefault -> "DEFAULT"
                        else -> profile.avatarMode
                    }
                    val id = saveId ?: UUID.randomUUID().toString().also { saveId = it }
                    account.saveProfile(id, profile.version, name.trim(), mode, assetId)
                    onSaved()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    val code = (failure as? LearningException)?.code
                    if (code !in uncertainAccountWrites) saveId = null
                    if (code == "CONFLICT") {
                        try {
                            profile = account.profile()
                            error = "Hồ sơ đã được cập nhật ở nơi khác. Kiểm tra rồi lưu lại."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (refreshFailure: Exception) {
                            error = accountError(refreshFailure)
                        }
                    } else {
                        error = accountError(failure)
                    }
                } finally {
                    busy = false
                }
            }
        }
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Bỏ thay đổi?") },
            text = { Text("Các thay đổi hồ sơ chưa được lưu.") },
            confirmButton = { TextButton(onBack) { Text("Bỏ thay đổi") } },
            dismissButton = { TextButton({ discard = false }) { Text("Tiếp tục chỉnh sửa") } },
        )
    }
}

internal val uncertainAccountWrites = setOf(
    "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN", "INVALID_RESPONSE", "COMMAND_PENDING",
)
