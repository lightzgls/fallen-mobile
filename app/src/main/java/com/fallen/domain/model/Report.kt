package com.fallen.domain.model

internal data class ReportTarget(val request: Map<String, Any?>, val title: String)

internal fun reportTarget(word: Word, deck: Deck?): ReportTarget? {
    if (word.id.startsWith("local:") || word.version <= 0) return null
    val request: Map<String, Any?> = if (deck == null) {
        buildMap {
            put("type", "WORD")
            put("wordId", word.id)
            put("wordVersion", word.version)
            word.releaseId?.let { put("releaseId", it) }
        }
    } else {
        mapOf("type" to "SET_WORD", "wordSetId" to deck.id, "revisionId" to deck.revisionId, "wordId" to word.id)
    }
    return ReportTarget(request, word.spelling)
}

internal enum class ReportCategory(val title: String) {
    MEANING("Nghĩa"), EXAMPLE_TRANSLATION("Ví dụ hoặc bản dịch"), IMAGE("Hình ảnh"),
    PRONUNCIATION("Phát âm"), OTHER("Khác"),
}

internal data class Report(
    val id: String,
    val category: ReportCategory?,
    val title: String,
    val description: String,
    val status: String,
    val createdAt: String,
    val publicResolution: String?,
)

internal data class ReportPage(val items: List<Report>, val cursor: String?)
