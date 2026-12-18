package com.fallen.presentation.features.reports

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.CenterLoading
import com.fallen.presentation.components.EmptyState
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.Green
import com.fallen.presentation.components.Header
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.StatusPill
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.SuccessSurface
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import com.fallen.domain.model.Report
import com.fallen.domain.port.ReportRepository

@Composable
internal fun ReportHistory(store: ReportRepository, onBack: () -> Unit) {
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

    val navigateBack: () -> Unit = {
        if (selected == null) onBack() else {
            selected = null
            detail = null
            error = null
        }
    }

    ReportHistoryContent(
        reports = reports,
        selectedId = selected,
        detail = detail,
        hasMore = cursor != null,
        busy = busy,
        error = error,
        onBack = navigateBack,
        onRetry = { retry++ },
        onSelectReport = { selected = it },
        onLoadMore = { loadCursor = cursor },
    )
}

@Composable
internal fun ReportHistoryContent(
    reports: List<Report>?,
    selectedId: String?,
    detail: Report?,
    hasMore: Boolean,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectReport: (String) -> Unit,
    onLoadMore: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize(), color = Paper) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            Header(
                title = if (selectedId == null) "Báo lỗi của tôi" else "Chi tiết báo lỗi",
                back = onBack,
                compact = true,
            )
            if (selectedId == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("report_history_list"),
                    contentPadding = PaddingValues(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (error != null) {
                        item { ErrorText(error, retry = onRetry) }
                    }
                    when {
                        busy && reports == null -> {
                            item {
                                FallenCard(color = SurfaceLow) {
                                    CenterLoading()
                                }
                            }
                        }
                        reports != null && reports.isEmpty() && error == null -> {
                            item {
                                EmptyState(
                                    title = "Chưa có báo lỗi",
                                    subtitle = "Bạn có thể báo lỗi từ vựng hoặc ví dụ ngay trên thẻ từ.",
                                    icon = AppIcon.Info,
                                )
                            }
                        }
                        reports != null -> {
                            items(reports, key = { it.id }) { report ->
                                FallenCard(
                                    modifier = Modifier.testTag("report_item_${report.id}"),
                                    onClick = { if (!busy) onSelectReport(report.id) },
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            report.title,
                                            Modifier.weight(1f),
                                            color = Ink,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
                                    }
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatusPill(statusTitle(report.status), tone = statusTone(report.status))
                                        Text(
                                            reportDay(report.createdAt),
                                            color = Muted,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                            if (hasMore) {
                                item {
                                    OutlineButton(
                                        label = "Tải thêm",
                                        enabled = !busy,
                                        loading = busy,
                                        modifier = Modifier.testTag("report_load_more"),
                                        onClick = onLoadMore,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    error?.let { ErrorText(it, retry = onRetry) }
                    if (busy && detail == null && error == null) {
                        FallenCard(color = SurfaceLow) {
                            CenterLoading()
                        }
                    }
                    detail?.let { report ->
                        FallenCard {
                            StatusPill(statusTitle(report.status), tone = statusTone(report.status))
                            Text(report.title, color = Ink, style = MaterialTheme.typography.titleLarge)
                            HorizontalDivider(color = Rule)
                            ReportMetaRow("Ngày gửi", reportDay(report.createdAt))
                            report.category?.let { ReportMetaRow("Loại vấn đề", it.title) }
                            HorizontalDivider(color = Rule)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.mo_ta), color = Muted, style = MaterialTheme.typography.labelLarge)
                                Text(report.description, color = Ink, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        report.publicResolution?.let { resolution ->
                            val cardColor = if (report.status == "RESOLVED") SuccessSurface else Tint
                            val textColor = if (report.status == "RESOLVED") Green else MaterialTheme.colorScheme.onPrimaryContainer
                            FallenCard(color = cardColor) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FallenIcon(
                                        if (report.status == "RESOLVED") AppIcon.Check else AppIcon.Info,
                                        Modifier.size(18.dp),
                                        tint = textColor,
                                    )
                                    Text(stringResource(R.string.ket_luan), color = textColor, style = MaterialTheme.typography.titleSmall)
                                }
                                Text(resolution, color = textColor, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportMetaRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelLarge)
        Text(value, color = Ink, style = MaterialTheme.typography.bodyMedium)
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

private fun statusTone(status: String): StatusTone = when (status) {
    "RESOLVED" -> StatusTone.SUCCESS
    "REJECTED" -> StatusTone.ERROR
    "WAITING_RELEASE" -> StatusTone.WARNING
    "OPEN", "IN_REVIEW" -> StatusTone.INFO
    else -> StatusTone.NEUTRAL
}

private fun reportDay(value: String): String = runCatching {
    Instant.parse(value).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
}.getOrDefault(value)
