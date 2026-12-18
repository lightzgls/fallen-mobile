package com.fallen.presentation.features.learning

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary

/** A learning action that asks before it runs. */
enum class ConfirmAction { CLEAR_HISTORY, REMOVE_SAVED, REMOVE_STUDY_WORD, END_SESSION, END_REVIEW_PRACTICE }

@Composable
internal fun ConfirmDialog(action: ConfirmAction, studyRemovalName: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val endingStudy = action == ConfirmAction.END_SESSION || action == ConfirmAction.END_REVIEW_PRACTICE
    val removingStudyWord = action == ConfirmAction.REMOVE_STUDY_WORD
    val (title, body, button) = when (action) {
        ConfirmAction.CLEAR_HISTORY -> Triple("Xóa lịch sử tra cứu?", "Những từ đã tra gần đây sẽ bị xóa khỏi thiết bị này.", "Xóa lịch sử")
        ConfirmAction.REMOVE_SAVED -> Triple("Xóa từ khỏi kho?", "Từ sẽ không còn trong kho từ của bạn.", "Xóa từ")
        ConfirmAction.REMOVE_STUDY_WORD -> Triple(
            "Bỏ lưu “$studyRemovalName”?", "Từ này sẽ được xóa khỏi Kho từ cùng lịch ôn của từ.", "Bỏ lưu",
        )
        ConfirmAction.END_SESSION -> Triple("Dừng buổi học?", "Kết quả của những từ đã đánh giá sẽ được lưu.", "Dừng học")
        ConfirmAction.END_REVIEW_PRACTICE -> Triple("Dừng luyện tập?", "Lịch ôn của các từ đã được lưu.", "Xem kết quả")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = Ink) }, text = { Text(body, color = Muted) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp).testTag(if (removingStudyWord) "confirm_unsave_study_word" else "confirm_stop"),
            ) {
                Text(button, color = if (endingStudy) Primary else MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    when {
                        removingStudyWord -> "Tiếp tục học"
                        endingStudy -> "Tiếp tục"
                        else -> "Hủy"
                    },
                    color = Ink,
                )
            }
        },
    )
}
