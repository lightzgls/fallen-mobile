package com.fallen.presentation.features.account

import androidx.compose.ui.res.stringResource
import com.fallen.platform.auth.GoogleCredentials
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.DeletionReceipt
import com.fallen.domain.port.DeletionReceiptStore
import com.fallen.core.errors.uncertainCallableWrites
import com.fallen.domain.port.AccountDeletionRepository
import com.fallen.domain.port.AccountRepository
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.CenterLoading
import com.fallen.presentation.theme.Danger
import com.fallen.presentation.components.DestructiveButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.White
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun DeleteAccountScreen(
    account: AccountRepository,
    deletion: AccountDeletionRepository,
    receipts: DeletionReceiptStore,
    onBack: () -> Unit,
    onTracking: (DeletionReceipt) -> Unit,
) {
    var days by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        error = null
        try {
            days = deletion.retentionDays()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = accountError(failure)
        }
    }

    DeleteAccountContent(
        days = days,
        confirmed = confirmed,
        busy = busy,
        error = error,
        onConfirmedChange = { confirmed = it },
        onRetry = { reload++ },
        onBack = { if (!busy) onBack() },
    ) {
        DeletionConfirmButton(account, onBusy = { busy = it }, onError = { error = it }) {
            val receipt = DeletionReceipt(account.uid ?: throw LearningException("UNAUTHENTICATED"))
            receipts.save(receipt)
            val tracked = try {
                deletion.submit(receipt)
                receipt.copy(accepted = true)
            } catch (failure: LearningException) {
                if (failure.code in uncertainCallableWrites) receipt else {
                    receipts.clear()
                    throw failure
                }
            }
            onTracking(tracked)
        }
    }
}

@Composable
internal fun DeleteAccountContent(
    days: Int?,
    confirmed: Boolean,
    busy: Boolean,
    error: String?,
    onConfirmedChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    confirmContent: @Composable () -> Unit,
) {
    AccountPage("Xóa tài khoản", onBack) {
        error?.let { ErrorText(it, retry = if (days == null) onRetry else null) }
        if (days == null) {
            if (error == null) {
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        } else {
            StatusBanner(
                title = "Hành động không thể hoàn tác",
                message = "Hồ sơ, ảnh, kho từ, tiến độ học, kết quả trò chơi, tổng kết AI và báo lỗi sẽ bị xóa.",
                tone = StatusTone.ERROR,
            )
            FallenCard(color = White) {
                StatusPill("Theo dõi trong $days ngày", tone = StatusTone.INFO)
                Text(
                    "Bạn có thể xem trạng thái trong $days ngày sau khi xóa hoàn tất.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .toggleable(
                        value = confirmed,
                        enabled = !busy,
                        role = Role.Checkbox,
                        onValueChange = onConfirmedChange,
                    )
                    .testTag("delete_confirm_row"),
                shape = MaterialTheme.shapes.medium,
                color = White,
                border = BorderStroke(1.dp, if (confirmed) Danger else Rule),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = confirmed,
                        onCheckedChange = null,
                        enabled = !busy,
                    )
                    Text(
                        stringResource(R.string.toi_xac_nhan_muon_xoa_tai),
                        color = Ink,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (confirmed) {
                confirmContent()
            }
        }
    }
}

@Composable
internal fun DeletionStatusScreen(
    account: AccountRepository,
    deletion: AccountDeletionRepository,
    receipt: DeletionReceipt,
    onTracking: (DeletionReceipt) -> Unit,
    onComplete: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var status by remember(receipt) { mutableStateOf<String?>(null) }
    var failureCode by remember(receipt) { mutableStateOf<String?>(null) }
    var error by remember(receipt) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(receipt, reload) {
        error = null
        failureCode = null
        try {
            while (true) {
                val state = deletion.status(receipt)
                status = state
                if (!receipt.accepted) {
                    onTracking(receipt.copy(accepted = true))
                    return@LaunchedEffect
                }
                if (state == "COMPLETE") break
                delay(5_000)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            failureCode = (failure as? LearningException)?.code
            error = "Chưa lấy được trạng thái xóa. Hãy thử lại."
        }
    }

    fun finishDeletion() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                onComplete()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = accountError(failure)
            } finally {
                busy = false
            }
        }
    }

    DeletionStatusContent(
        status = status,
        failureCode = failureCode,
        receiptAccepted = receipt.accepted,
        sameUser = account.uid == receipt.uid,
        busy = busy,
        error = error,
        onComplete = ::finishDeletion,
        onReload = { reload++ },
    ) {
        DeletionConfirmButton(account, onBusy = { busy = it }, onError = { error = it }) {
            deletion.submit(receipt)
            onTracking(receipt.copy(accepted = true))
        }
    }
}

@Composable
internal fun DeletionStatusContent(
    status: String?,
    failureCode: String?,
    receiptAccepted: Boolean,
    sameUser: Boolean,
    busy: Boolean,
    error: String?,
    onComplete: () -> Unit,
    onReload: () -> Unit,
    resubmitContent: @Composable () -> Unit,
) {
    val complete = status == "COMPLETE"
    val canFinish = complete || (receiptAccepted && failureCode == "PERMISSION_DENIED")
    val canResubmit = !receiptAccepted && failureCode == "PERMISSION_DENIED" && sameUser

    BackHandler(enabled = !canFinish) {}
    BackHandler(enabled = canFinish && !busy) { onComplete() }

    AccountPage(if (complete) "Đã xóa tài khoản" else "Trạng thái xóa tài khoản", onBack = null) {
        val (pillLabel, pillTone, pillIcon) = when (status) {
            "COMPLETE" -> Triple("Hoàn tất", StatusTone.SUCCESS, AppIcon.Check)
            "FAILED_RETRYABLE" -> Triple("Máy chủ đang thử lại", StatusTone.WARNING, AppIcon.Refresh)
            "RUNNING", "QUEUED" -> Triple("Đang xử lý", StatusTone.INFO, AppIcon.Refresh)
            else -> Triple("Đang xác nhận", StatusTone.NEUTRAL, AppIcon.Info)
        }
        FallenCard(color = White) {
            StatusPill(pillLabel, tone = pillTone, icon = pillIcon)
            Text(
                when (status) {
                    "COMPLETE" -> "Tài khoản và dữ liệu trên máy chủ đã được xóa."
                    "FAILED_RETRYABLE" -> "Máy chủ sẽ tiếp tục xử lý yêu cầu xóa."
                    "RUNNING", "QUEUED" -> "Yêu cầu đã được tiếp nhận. Bạn có thể mở lại ứng dụng để xem tiến độ."
                    else -> "Đang xác nhận yêu cầu xóa tài khoản."
                },
                color = Ink,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        error?.let { ErrorText(it) }
        when {
            canFinish -> {
                AccountButton(
                    label = "Về Hôm nay",
                    enabled = !busy,
                    loading = busy,
                    modifier = Modifier.testTag("deletion_done_button"),
                    onClick = onComplete,
                )
            }
            canResubmit -> {
                StatusBanner(
                    title = "Cần xác thực lại để gửi yêu cầu",
                    message = "Yêu cầu xóa trước đó chưa được xác nhận trên máy chủ. Hãy xác thực lại bên dưới.",
                    tone = StatusTone.WARNING,
                )
                resubmitContent()
            }
            error != null -> {
                OutlineButton(
                    label = "Kiểm tra lại",
                    enabled = !busy,
                    modifier = Modifier.testTag("deletion_retry_button"),
                    onClick = onReload,
                )
            }
            else -> {
                FallenCard(color = SurfaceLow) {
                    CenterLoading()
                }
            }
        }
    }
}

@Composable
private fun DeletionConfirmButton(
    account: AccountRepository,
    onBusy: (Boolean) -> Unit,
    onError: (String?) -> Unit,
    onConfirmed: suspend () -> Unit,
) {
    val context = LocalContext.current
    val googleClientId = androidx.compose.ui.res.stringResource(R.string.google_web_client_id)
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    DeletionConfirmContent(
        hasPassword = account.hasPassword,
        googleAvailable = googleClientId.isNotBlank(),
        password = password,
        busy = busy,
        onPasswordChange = { password = it },
        onSubmit = {
            busy = true
            onBusy(true)
            onError(null)
            scope.launch {
                try {
                    if (account.hasPassword) account.reauthenticate(password)
                    else account.reauthenticateWithGoogle(GoogleCredentials.idToken(context, googleClientId))
                    password = ""
                    onConfirmed()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    onError(accountError(failure))
                } finally {
                    busy = false
                    onBusy(false)
                }
            }
        },
    )
}

@Composable
internal fun DeletionConfirmContent(
    hasPassword: Boolean,
    googleAvailable: Boolean,
    password: String,
    busy: Boolean,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val canSubmit = !busy && if (hasPassword) password.isNotEmpty() else googleAvailable

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (hasPassword) {
            FallenPasswordField(
                label = "Mật khẩu hiện tại",
                value = password,
                enabled = !busy,
                visibilityKey = "delete_pw",
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        if (canSubmit) onSubmit()
                    },
                ),
                inputTag = "delete_pw_input",
                toggleTag = "delete_pw_toggle",
                onChange = onPasswordChange,
            )
        } else if (!googleAvailable) {
            StatusBanner(
                message = "Xác thực lại bằng Google chưa được kích hoạt trên bản dựng này để xóa tài khoản.",
                tone = StatusTone.WARNING,
            )
        }
        DestructiveButton(
            label = if (hasPassword) "Xác thực và xóa tài khoản" else "Xác thực bằng Google và xóa",
            enabled = canSubmit,
            loading = busy,
            modifier = Modifier.testTag("delete_submit_button"),
            onClick = onSubmit,
        )
    }
}
