package com.fallen.presentation.features.account

import androidx.compose.ui.res.stringResource
import com.fallen.R
import com.fallen.platform.media.readAvatar
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.core.errors.uncertainCallableWrites
import com.fallen.domain.model.AccountProfile
import com.fallen.domain.port.AccountRepository
import com.fallen.domain.model.AvatarDraft
import com.fallen.domain.port.AvatarRepository
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.Asset
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.OnPrimary
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.White
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileAvatar(
    displayName: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    preview: ImageBitmap? = null,
    description: String? = "Ảnh đại diện",
    onClick: (() -> Unit)? = null,
    clickEnabled: Boolean = true,
    showEditBadge: Boolean = false,
) {
    val initials = remember(displayName) {
        displayName.trim().split(Regex("\\s+")).take(2)
            .joinToString("") { it.take(1).uppercase() }
    }
    val fallback: @Composable () -> Unit = {
        if (initials.isBlank()) FallenIcon(AppIcon.User, Modifier.size(22.dp), tint = Primary)
        else Text(initials, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleMedium)
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            enabled = clickEnabled,
            role = Role.Button,
            onClickLabel = "Chọn ảnh đại diện",
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier.size(48.dp).then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.matchParentSize()
                .clip(CircleShape)
                .background(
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
        if (showEditBadge) {
            Box(
                Modifier.align(Alignment.BottomEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Primary)
                    .border(1.5.dp, White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                FallenIcon(AppIcon.Camera, Modifier.size(13.dp), tint = OnPrimary)
            }
        }
    }
}

@Composable
internal fun EditProfileCard(
    initial: AccountProfile,
    account: AccountRepository,
    avatars: AvatarRepository,
    cancelRequest: Int,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onForceClose: () -> Unit = onCancel,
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
        if (busy) return
        if (saveId != null) {
            onForceClose()
            return
        }
        if (dirty) discard = true else onCancel()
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
                    val draft = readAvatar(context.contentResolver, uri)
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

    fun submitSave() {
        if (busy || name.isBlank() || (!dirty && saveId == null)) return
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

    EditProfileCardContent(
        displayName = name,
        avatarUrl = profile.avatarUrl.takeUnless { useDefault },
        avatarPreview = preview,
        canResetAvatar = selected != null || (profile.avatarMode != "DEFAULT" && !useDefault),
        dirty = dirty,
        busy = busy,
        uncertainSave = saveId != null,
        error = error,
        onNameChange = { name = it.take(50) },
        onPickAvatar = { if (canEdit) pick.launch("image/*") },
        onUseDefaultAvatar = {
            selected = null
            preview = null
            useDefault = profile.avatarMode != "DEFAULT"
        },
        onCancel = ::cancel,
        onForceClose = onForceClose,
        onSave = ::submitSave,
    )

    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.bo_thay_doi_question)) },
            text = { Text(stringResource(R.string.cac_thay_doi_ho_so_chua)) },
            confirmButton = {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.bo_thay_doi)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { discard = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.tiep_tuc_chinh_sua)) }
            },
        )
    }
}

@Composable
internal fun EditProfileCardContent(
    displayName: String,
    avatarUrl: String?,
    avatarPreview: ImageBitmap?,
    canResetAvatar: Boolean,
    dirty: Boolean,
    busy: Boolean,
    uncertainSave: Boolean,
    error: String?,
    onNameChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onUseDefaultAvatar: () -> Unit,
    onCancel: () -> Unit,
    onForceClose: () -> Unit,
    onSave: () -> Unit,
) {
    val canEdit = !busy && !uncertainSave
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val compactRow = LocalDensity.current.fontScale < 1.3f && !uncertainSave

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(
                displayName = displayName,
                avatarUrl = avatarUrl,
                modifier = Modifier.size(68.dp).testTag("edit_profile_avatar"),
                preview = avatarPreview,
                onClick = onPickAvatar,
                clickEnabled = canEdit,
                showEditBadge = canEdit,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = onPickAvatar,
                    enabled = canEdit,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("edit_profile_pick_avatar"),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, Rule),
                ) {
                    FallenIcon(AppIcon.Camera, Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.chon_anh))
                }
                if (canResetAvatar) {
                    TextButton(
                        onClick = onUseDefaultAvatar,
                        enabled = canEdit,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.dung_anh_mac_dinh)) }
                }
            }
        }
        AccountTextField(
            label = "Tên hiển thị",
            value = displayName,
            enabled = canEdit,
            leadingIcon = AppIcon.User,
            error = if (dirty && displayName.isBlank()) "Tên hiển thị không được để trống." else null,
            supportingText = "${displayName.length}/50",
            keyboardType = KeyboardType.Text,
            capitalization = KeyboardCapitalization.Words,
            autoCorrectEnabled = true,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    if (canEdit && dirty && displayName.isNotBlank()) onSave()
                },
            ),
            inputTag = "edit_profile_name_input",
            onChange = onNameChange,
        )
        if (uncertainSave) {
            StatusBanner(
                title = "Chưa xác nhận được kết quả lưu",
                message = error ?: "Mất kết nối. Hãy kiểm tra xem hồ sơ đã được lưu chưa.",
                tone = StatusTone.WARNING,
            )
        } else if (error != null) {
            ErrorText(error)
        }
        if (uncertainSave) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(
                    label = if (busy) "Đang kiểm tra…" else "Thử lại",
                    enabled = !busy,
                    loading = busy,
                    modifier = Modifier.testTag("edit_profile_save"),
                    onClick = onSave,
                )
                OutlineButton(
                    label = "Đóng",
                    enabled = !busy,
                    modifier = Modifier.testTag("edit_profile_escape"),
                    onClick = onForceClose,
                )
            }
        } else if (compactRow) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlineButton(
                    label = "Hủy",
                    modifier = Modifier.weight(1f).testTag("edit_profile_cancel"),
                    enabled = canEdit,
                    onClick = onCancel,
                )
                ActionButton(
                    label = if (busy) "Đang lưu…" else "Lưu thay đổi",
                    modifier = Modifier.weight(1f).testTag("edit_profile_save"),
                    enabled = !busy && dirty && displayName.isNotBlank(),
                    loading = busy,
                    onClick = onSave,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(
                    label = if (busy) "Đang lưu…" else "Lưu thay đổi",
                    enabled = !busy && dirty && displayName.isNotBlank(),
                    loading = busy,
                    modifier = Modifier.testTag("edit_profile_save"),
                    onClick = onSave,
                )
                OutlineButton(
                    label = "Hủy",
                    enabled = canEdit,
                    modifier = Modifier.testTag("edit_profile_cancel"),
                    onClick = onCancel,
                )
            }
        }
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
