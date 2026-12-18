package com.fallen.presentation.features.learning

import com.fallen.core.errors.LearningException
import kotlinx.coroutines.CancellationException

/** The learner has to sign in before the backend accepts this. */
internal fun Exception.isAuthRequired() = (this as? LearningException)?.code in setOf("UNAUTHENTICATED", "AUTH_REQUIRED")

/** The learner's data changed elsewhere; the screen has to reload before trying again. */
internal fun Exception.isConflict() = (this as? LearningException)?.code in setOf("CONFLICT", "STALE", "FAILED_PRECONDITION")

/** What to tell the learner when a learning action fails. Cancellation is not a failure, so it is rethrown. */
internal fun Exception.userMessage(): String {
    if (this is CancellationException) throw this
    return when ((this as? LearningException)?.code) {
        "UNAUTHENTICATED", "AUTH_REQUIRED" -> "Đăng nhập để tiếp tục."
        "PERMISSION_DENIED" -> "Bạn không có quyền thực hiện thao tác này."
        "CONFLICT", "STALE", "FAILED_PRECONDITION" -> "Dữ liệu đã thay đổi. Vui lòng tải lại và thử lại."
        "WORD_NOT_FOUND", "NOT_FOUND", "RELEASE_UNAVAILABLE" -> "Không tìm thấy mục từ này. Vui lòng tra cứu lại."
        "DECK_NOT_FOUND", "REVISION_NOT_FOUND" -> "Bộ từ không còn khả dụng. Vui lòng tải lại."
        "WORD_VERSION_INVALID" -> "Mục từ đã có bản mới. Vui lòng tra cứu lại."
        "EMPTY_SOURCE" -> "Chưa có từ để học hoặc ôn."
        "VALIDATION_FAILED", "INVALID_ARGUMENT" -> "Thông tin chưa hợp lệ. Vui lòng kiểm tra và thử lại."
        "COMMAND_PENDING" -> "Thao tác đang được xử lý. Vui lòng thử lại sau."
        "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN" -> "Chưa kết nối được. Vui lòng thử lại."
        "RESOURCE_EXHAUSTED" -> "Máy chủ đang bận. Vui lòng thử lại."
        "INVALID_RESPONSE" -> "Chưa đọc được dữ liệu. Vui lòng thử lại."
        else -> "Đã có lỗi. Vui lòng thử lại."
    }
}
