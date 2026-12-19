package com.fallen.presentation.features.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.core.errors.uncertainCallableWrites
import com.fallen.domain.model.ReportCategory
import com.fallen.domain.model.ReportTarget
import com.fallen.domain.port.ReportRepository
import com.fallen.presentation.components.CenterLoading
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.features.account.AccountButton
import com.fallen.presentation.features.account.accountFieldColors
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(store: ReportRepository, target: ReportTarget, onClose: () -> Unit, onHistory: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember(target) { mutableStateOf<String?>(null) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf(ReportCategory.MEANING) }
    var description by rememberSaveable { mutableStateOf("") }
    var commandId by rememberSaveable { mutableStateOf<String?>(null) }
    var sent by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(target, reload) {
        error = null
        try {
            title = store.context(target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = reportError(failure)
        }
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }) {
        ReportSheetContent(
            title = title,
            category = category,
            description = description,
            busy = busy,
            hasPendingCommand = commandId != null,
            sent = sent,
            error = error,
            onCategoryChange = { category = it },
            onDescriptionChange = { description = it.take(1000) },
            onRetryLoad = { reload++ },
            onSubmit = {
                val id = commandId ?: UUID.randomUUID().toString().also { commandId = it }
                busy = true
                error = null
                scope.launch {
                    try {
                        store.submit(id, target, category, description.trim())
                        commandId = null
                        sent = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        if ((failure as? LearningException)?.code !in uncertainCallableWrites) commandId = null
                        error = reportError(failure)
                    } finally {
                        busy = false
                    }
                }
            },
            onHistory = onHistory,
            onClose = onClose,
        )
    }
}

@Composable
internal fun ReportSheetContent(
    title: String?,
    category: ReportCategory,
    description: String,
    busy: Boolean,
    hasPendingCommand: Boolean,
    sent: Boolean,
    error: String?,
    onCategoryChange: (ReportCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onRetryLoad: () -> Unit,
    onSubmit: () -> Unit,
    onHistory: () -> Unit,
    onClose: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.bao_loi_hoc_lieu),
            Modifier.semantics { heading() },
            color = Ink,
            style = MaterialTheme.typography.titleLarge,
        )
        if (hasPendingCommand && !sent) {
            StatusBanner(
                title = "Chưa xác nhận được kết quả gửi",
                message = error ?: "Kết nối bị gián đoạn khi gửi báo lỗi. Bạn có thể thử lại hoặc đóng bảng này.",
                tone = StatusTone.WARNING,
            )
        } else if (error != null) {
            ErrorText(error, retry = if (title == null) onRetryLoad else null)
        }
        when {
            sent -> {
                StatusBanner(
                    title = "Đã gửi báo lỗi",
                    message = "Cảm ơn bạn đã góp ý. Bạn có thể theo dõi kết quả xử lý trong lịch sử báo lỗi.",
                    tone = StatusTone.SUCCESS,
                )
                AccountButton("Xem báo lỗi của tôi", modifier = Modifier.testTag("report_history_button"), onClick = onHistory)
                OutlineButton("Đóng", modifier = Modifier.testTag("report_close_button"), onClick = onClose)
            }
            title == null -> {
                if (error == null) {
                    FallenCard(color = SurfaceLow) {
                        CenterLoading()
                    }
                }
            }
            else -> {
                FallenCard(color = Tint) {
                    Text(
                        title,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                val editable = !busy && !hasPendingCommand
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeading("Loại vấn đề")
                    FlowRow(
                        Modifier.fillMaxWidth().selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReportCategory.entries.forEach { item ->
                            FilterChip(
                                selected = category == item,
                                onClick = { onCategoryChange(item) },
                                label = { Text(item.title) },
                                enabled = editable,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { onDescriptionChange(it.take(1000)) },
                    modifier = Modifier.fillMaxWidth().testTag("report_description_input"),
                    enabled = editable,
                    label = { Text(stringResource(R.string.mo_ta_van_de)) },
                    placeholder = { Text(stringResource(R.string.mo_ta_ngan_noi_dung_can), color = Muted) },
                    supportingText = {
                        Text(
                            "${description.length} / 1000 ký tự",
                            Modifier.fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            color = Muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    minLines = 3,
                    shape = MaterialTheme.shapes.medium,
                    colors = accountFieldColors(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = true,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                        },
                    ),
                )
                AccountButton(
                    label = if (hasPendingCommand) "Thử lại" else "Gửi báo lỗi",
                    enabled = !busy && (hasPendingCommand || description.isNotBlank()),
                    loading = busy,
                    modifier = Modifier.testTag("report_submit_button"),
                    onClick = onSubmit,
                )
                if (hasPendingCommand) {
                    OutlineButton(
                        label = "Đóng",
                        enabled = !busy,
                        modifier = Modifier.testTag("report_escape_close"),
                        onClick = onClose,
                    )
                }
            }
        }
    }
}

internal fun reportError(error: Exception): String = when ((error as? LearningException)?.code) {
    "CONFLICT", "NOT_FOUND", "RELEASE_UNAVAILABLE", "VALIDATION_FAILED" -> "Học liệu đã thay đổi. Hãy mở lại nội dung rồi thử."
    "PERMISSION_DENIED" -> "Bạn chưa có quyền xem báo lỗi hoặc học liệu này."
    else -> "Chưa hoàn tất thao tác báo lỗi. Hãy thử lại."
}
