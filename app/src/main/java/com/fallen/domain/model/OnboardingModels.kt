package com.fallen.domain.model

data class InterestTopic(
    val id: String,
    val titleVi: String,
    val titleEn: String,
    val subtitle: String,
    val coverAsset: String? = null,
    val cardHeightDp: Int,
    val description: String? = null,
)

data class InterestDraft(
    val selectedTopicIds: List<String> = emptyList(),
    val skipped: Boolean = false,
    val completed: Boolean = false,
) {
    val totalSelectedCount: Int get() = selectedTopicIds.size
    val hasSelection: Boolean get() = totalSelectedCount > 0

    fun allTopicLabels(catalog: List<InterestTopic> = DefaultInterestTopics): List<String> {
        val byId = catalog.associateBy(InterestTopic::id)
        return normalizeLegacyTopicIds(selectedTopicIds).mapNotNull { byId[it]?.titleVi }
    }
}

/**
 * Canonical fallback topics matching fallen-backend's topic-catalog.json IDs and titles.
 * When online, live topics from getLearningTopics enrich/replace this catalog.
 */
internal val DefaultInterestTopics: List<InterestTopic> = listOf(
    InterestTopic("travel", "Du lịch", "Travel", "Sân bay, khách sạn, hỏi đường", "9b86b.png", 196),
    InterestTopic("food", "Ăn uống", "Food", "Gọi món, hương vị, bữa ăn", "418d4.png", 204),
    InterestTopic("daily", "Sinh hoạt hằng ngày", "Daily Life", "Thói quen, gia đình, trò chuyện", "d9128.png", 168),
    InterestTopic("camping", "Cắm trại", "Camping", "Ngoài trời, lều trại, thiên nhiên", "a1cb1.png", 184),
)

internal fun enrichBackendTopic(id: String, title: String, index: Int): InterestTopic {
    DefaultInterestTopics.firstOrNull { it.id == id }?.let { known ->
        return known.copy(titleVi = title.ifBlank { known.titleVi })
    }
    val heights = listOf(160, 184, 168, 196)
    return InterestTopic(
        id = id,
        titleVi = title.ifBlank { id },
        titleEn = id.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
        subtitle = "Chủ đề gợi ý từ hệ thống",
        coverAsset = null,
        cardHeightDp = heights[index % heights.size],
    )
}

internal fun enrichBackendTopic(id: String, title: String, description: String?, image: String?, index: Int): InterestTopic {
    val fallback = enrichBackendTopic(id, title, index)
    return fallback.copy(
        subtitle = description?.takeIf(String::isNotBlank) ?: "Chủ đề học tiếng Anh",
        description = description?.takeIf(String::isNotBlank),
        coverAsset = image?.takeIf(String::isNotBlank),
    )
}

/** Remove duplicates while retaining topic IDs exactly as published by the server. */
internal fun normalizeLegacyTopicIds(ids: List<String>): List<String> = ids.distinct()
