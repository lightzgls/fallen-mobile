package com.fallen.presentation.features.account

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.data.local.DeletionReceipt
import com.fallen.data.local.DeletionReceiptStore
import com.fallen.data.remote.callable.uncertainCallableWrites
import com.fallen.data.store.AccountDeletionStore
import com.fallen.data.store.AccountStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun DeleteAccountScreen(
    account: AccountStore,
    deletion: AccountDeletionStore,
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

    AccountPage("Xóa tài khoản", { if (!busy) onBack() }) {
        AccountError(error)
        if (days == null) {
            if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else AccountButton("Thử lại") { reload++ }
        } else {
            Text("Hồ sơ, ảnh, kho từ, tiến độ học, kết quả trò chơi, tổng kết AI và báo lỗi sẽ bị xóa.")
            Text("Bạn có thể xem trạng thái trong $days ngày sau khi xóa hoàn tất.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(confirmed, { confirmed = it }, enabled = !busy)
                Text("Tôi xác nhận muốn xóa tài khoản.")
            }
            if (confirmed) {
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
    }
}

@Composable
internal fun DeletionStatusScreen(
    account: AccountStore,
    deletion: AccountDeletionStore,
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

    val complete = status == "COMPLETE"
    AccountPage(if (complete) "Đã xóa tài khoản" else "Trạng thái xóa tài khoản", {}) {
        Text(when (status) {
            "COMPLETE" -> "Tài khoản và dữ liệu trên máy chủ đã được xóa."
            "FAILED_RETRYABLE" -> "Máy chủ sẽ tiếp tục xử lý yêu cầu xóa."
            "RUNNING", "QUEUED" -> "Yêu cầu đã được tiếp nhận. Bạn có thể mở lại ứng dụng để xem tiến độ."
            else -> "Đang xác nhận yêu cầu xóa tài khoản."
        })
        AccountError(error)
        val canResubmit = !receipt.accepted && failureCode == "PERMISSION_DENIED" && account.uid == receipt.uid
        when {
            complete || (receipt.accepted && failureCode == "PERMISSION_DENIED") -> {
                AccountButton("Về Hôm nay", !busy) {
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
            }
            canResubmit -> {
                DeletionConfirmButton(account, onBusy = {}, onError = { error = it }) {
                    deletion.submit(receipt)
                    onTracking(receipt.copy(accepted = true))
                }
            }
            error != null -> AccountButton("Kiểm tra lại") { reload++ }
            else -> LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DeletionConfirmButton(
    account: AccountStore,
    onBusy: (Boolean) -> Unit,
    onError: (String?) -> Unit,
    onConfirmed: suspend () -> Unit,
) {
    val context = LocalContext.current
    val googleClientId = stringResource(R.string.google_web_client_id)
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    if (account.hasPassword) {
        PasswordField("Mật khẩu hiện tại", password, !busy) { password = it }
    }
    AccountButton(
        if (account.hasPassword) "Xác thực và xóa tài khoản" else "Xác thực bằng Google và xóa",
        !busy && if (account.hasPassword) password.isNotEmpty() else googleClientId.isNotBlank(),
    ) {
        busy = true
        onBusy(true)
        onError(null)
        scope.launch {
            try {
                if (account.hasPassword) account.reauthenticate(password)
                else account.reauthenticateWithGoogle(context, googleClientId)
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
    }
}
