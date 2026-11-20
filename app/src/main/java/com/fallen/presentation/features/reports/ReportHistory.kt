package com.fallen.presentation.features.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fallen.presentation.features.account.AccountError
import com.fallen.presentation.features.account.AccountPage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import com.fallen.presentation.components.*

@Composable
internal fun ReportHistory(store: ReportStore, onBack: () -> Unit) {
    var reports by remember { mutableStateOf<List<Report>?>(null) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var loadCursor by remember { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Report?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected, loadCursor, retry) {
        busy = true
        error = null
        try {
            val id = selected
            if (id != null) {
                detail = store.detail(id)
            } else if (reports == null || loadCursor != null) {
                val page = store.history(loadCursor)
                reports = (if (loadCursor == null) emptyList() else reports.orEmpty()) + page.items
                cursor = page.cursor
                loadCursor = null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = reportError(failure)
        } finally {
            busy = false
        }
    }

    AccountPage(if (selected == null) "Báo lỗi của tôi" else "Chi tiết báo lỗi", {
        if (selected == null) onBack() else {
            selected = null
            detail = null
        }
    }) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AccountError(error)
        if (error != null) OutlinedButton({ retry++ }, enabled = !busy) { Text("Thử lại") }
        if (selected == null) {
            if (reports?.isEmpty() == true) Text("Bạn chưa gửi báo lỗi nào.")
            reports.orEmpty().forEach { report ->
                FallenCard(onClick = { if (!busy) selected = report.id }) {
                        Text(report.title, style = MaterialTheme.typography.titleMedium)
                        Text(statusTitle(report.status), color = Primary, style = MaterialTheme.typography.labelLarge)
                        Text(reportDay(report.createdAt), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (cursor != null) OutlinedButton({ loadCursor = cursor }, enabled = !busy) { Text("Tải thêm") }
        } else {
            detail?.let { report ->
                FallenCard {
                Text(report.title, style = MaterialTheme.typography.titleLarge)
                Text(statusTitle(report.status), color = MaterialTheme.colorScheme.primary)
                Text(reportDay(report.createdAt))
                report.category?.let { Text(it.title) }
                Text(report.description)
                report.publicResolution?.let {
                    Text("Kết luận", style = MaterialTheme.typography.titleMedium)
                    Text(it)
                }
                }
            }
        }
    }
}

private fun statusTitle(status: String): String = when (status) {
    "OPEN" -> "Đã tiếp nhận"
    "IN_REVIEW" -> "Đang xem xét"
    "WAITING_RELEASE" -> "Chờ phát hành"
    "RESOLVED" -> "Đã xử lý"
    "REJECTED" -> "Đã từ chối"
    else -> "Đang cập nhật"
}

private fun reportDay(value: String): String = runCatching {
    Instant.parse(value).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
}.getOrDefault(value)
