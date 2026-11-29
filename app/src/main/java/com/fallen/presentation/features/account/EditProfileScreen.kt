package com.fallen.presentation.features.account

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.uncertainCallableWrites
import com.fallen.data.store.AccountProfile
import com.fallen.data.store.AccountStore
import com.fallen.data.store.AvatarDraft
import com.fallen.data.store.AvatarStore
import com.fallen.presentation.components.Asset
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Primary
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileAvatar(
    displayName: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier.size(48.dp),
    preview: ImageBitmap? = null,
    description: String? = "Ảnh đại diện",
) {
    val initials = remember(displayName) {
        displayName.trim().split(Regex("\\s+")).take(2)
            .joinToString("") { it.take(1).uppercase() }
    }
    val fallback: @Composable () -> Unit = {
        if (initials.isBlank()) FallenIcon(AppIcon.User, Modifier.size(22.dp), tint = Primary)
        else Text(initials, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleMedium)
    }
    Box(
        modifier.clip(CircleShape).background(
            lerp(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, 0.16f),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (preview != null) {
            Image(preview, "Ảnh đại diện xem trước", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else if (avatarUrl != null) {
            key(avatarUrl) {
                Asset(avatarUrl, Modifier.matchParentSize(), description, ContentScale.Crop, fallback = fallback)
            }
        } else {
            fallback()
        }
    }
}

@Composable
internal fun EditProfileCard(
    initial: AccountProfile,
    account: AccountStore,
    avatars: AvatarStore,
    cancelRequest: Int,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf(initial) }
    var name by remember { mutableStateOf(initial.displayName) }
    var selected by remember { mutableStateOf<AvatarDraft?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var useDefault by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saveId by remember { mutableStateOf<String?>(null) }
    var handledCancel by remember { mutableIntStateOf(cancelRequest) }
    val dirty = name.trim() != profile.displayName || selected != null || useDefault
    val canEdit = !busy && saveId == null

    fun cancel() {
        if (canEdit) {
            if (dirty) discard = true else onCancel()
        }
    }

    LaunchedEffect(cancelRequest) {
        if (cancelRequest != handledCancel) {
            handledCancel = cancelRequest
            cancel()
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            error = null
            scope.launch {
                try {
                    val draft = avatars.read(context.contentResolver, uri)
                    preview = decodeAvatarPreview(draft)
                    selected = draft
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(
                name,
                profile.avatarUrl.takeUnless { useDefault },
                Modifier.size(68.dp),
                preview,
            )
            Column {
                OutlinedButton({ pick.launch("image/*") }, enabled = canEdit) {
                    FallenIcon(AppIcon.Camera, Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Chọn ảnh")
                }
                if (selected != null || (profile.avatarMode != "DEFAULT" && !useDefault)) {
                    TextButton({
                        selected = null
                        preview = null
                        useDefault = profile.avatarMode != "DEFAULT"
                    }, enabled = canEdit) { Text("Dùng ảnh mặc định") }
                }
            }
        }
        OutlinedTextField(
            name, { name = it.take(50) }, Modifier.fillMaxWidth(), enabled = canEdit,
            label = { Text("Tên hiển thị") }, singleLine = true,
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AccountError(error)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::cancel, enabled = canEdit) { Text("Hủy") }
            val saveLabel = when {
                busy -> "Đang xử lý…"
                saveId != null -> "Thử lại"
                else -> "Lưu thay đổi"
            }
            ActionButton(saveLabel, modifier = Modifier.weight(1f),
                enabled = !busy && dirty && name.isNotBlank()) {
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
                        if (code !in uncertainCallableWrites) saveId = null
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
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Bỏ thay đổi?") },
            text = { Text("Các thay đổi hồ sơ chưa được lưu.") },
            confirmButton = { TextButton(onCancel) { Text("Bỏ thay đổi") } },
            dismissButton = { TextButton({ discard = false }) { Text("Tiếp tục chỉnh sửa") } },
        )
    }
}

private suspend fun decodeAvatarPreview(draft: AvatarDraft): ImageBitmap = withContext(Dispatchers.Default) {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(draft.bytes, 0, draft.bytes.size, options)
    val longestSide = maxOf(options.outWidth, options.outHeight)
    options.inSampleSize = 1
    while (longestSide / options.inSampleSize > 512) options.inSampleSize *= 2
    options.inJustDecodeBounds = false
    BitmapFactory.decodeByteArray(draft.bytes, 0, draft.bytes.size, options)?.asImageBitmap()
        ?: throw LearningException("AVATAR_UNAVAILABLE")
}
