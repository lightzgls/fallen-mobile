package com.fallen.presentation.features.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.uncertainCallableWrites
import com.fallen.presentation.features.account.AccountButton
import com.fallen.presentation.features.account.AccountError
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(store: ReportStore, target: ReportTarget, onClose: () -> Unit, onHistory: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember(target) { mutableStateOf<String?>(null) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var categoryMenu by remember { mutableStateOf(false) }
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

    ModalBottomSheet(onDismissRequest = { if (!busy && commandId == null) onClose() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Báo lỗi học liệu", style = MaterialTheme.typography.titleLarge)
            AccountError(error)
            when {
                sent -> {
                    Text("Đã gửi báo lỗi. Bạn có thể theo dõi kết quả trong lịch sử.")
                    AccountButton("Xem báo lỗi của tôi", onClick = onHistory)
                    OutlinedButton(onClose) { Text("Đóng") }
                }
                title == null -> {
                    if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else AccountButton("Thử lại") { reload++ }
                }
                else -> {
                    Text(title.orEmpty())
                    val editable = !busy && commandId == null
                    Column {
                        Text("Loại vấn đề")
                        OutlinedButton({ categoryMenu = true }, Modifier.fillMaxWidth(), enabled = editable) { Text(category.title) }
                        DropdownMenu(categoryMenu, { categoryMenu = false }) {
                            ReportCategory.entries.forEach { item ->
                                DropdownMenuItem({ Text(item.title) }, {
                                    category = item
                                    categoryMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(
                        description, { description = it.take(1000) }, Modifier.fillMaxWidth(), enabled = editable,
                        label = { Text("Mô tả vấn đề") }, supportingText = { Text("${description.length} / 1000 ký tự") },
                        minLines = 3,
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    AccountButton(if (commandId == null) "Gửi báo lỗi" else "Thử lại", !busy && description.isNotBlank()) {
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
                    }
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
