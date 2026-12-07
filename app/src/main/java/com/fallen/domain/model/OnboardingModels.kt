package com.fallen.domain.model

data class InterestTopic(
    val id: String,
    val titleVi: String,
    val titleEn: String,
    val subtitle: String,
    val coverAsset: String? = null,
    val cardHeightDp: Int,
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

private val topicCoverIds = setOf(
    "food", "daily", "travel", "camping", "family", "home", "shopping", "work", "study",
    "health", "technology", "sports", "leisure", "nature", "transport", "finance", "emotions", "culture",
)

internal fun topicCoverAsset(id: String): String? =
    if (id in topicCoverIds) "topic-$id.jpg" else null

/**
 * Canonical fallback topics matching fallen-backend's topic-catalog.json IDs and titles.
 * When online, live topics from getLearningTopics enrich/replace this catalog.
 */
internal val DefaultInterestTopics: List<InterestTopic> = listOf(
    InterestTopic("travel", "Du lịch", "Travel", "Sân bay, khách sạn, hỏi đường", topicCoverAsset("travel"), 196),
    InterestTopic("food", "Ăn uống", "Food", "Gọi món, hương vị, bữa ăn", topicCoverAsset("food"), 204),
    InterestTopic("daily", "Sinh hoạt hằng ngày", "Daily Life", "Thói quen, gia đình, trò chuyện", topicCoverAsset("daily"), 168),
    InterestTopic("camping", "Cắm trại", "Camping", "Ngoài trời, lều trại, thiên nhiên", topicCoverAsset("camping"), 184),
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
        coverAsset = topicCoverAsset(id),
        cardHeightDp = heights[index % heights.size],
    )
}

internal fun normalizeLegacyTopicIds(ids: List<String>): List<String> = ids.map { id ->
    when (id) {
        "food_coffee" -> "food"
        "daily_life" -> "daily"
        "nature" -> "camping"
        else -> id
    }
}.distinct()
