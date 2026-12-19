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

    fun allTopicLabels(titlesById: Map<String, String>): List<String> =
        normalizeLegacyTopicIds(selectedTopicIds, titlesById.keys).mapNotNull(titlesById::get)
}

/** The topic as a tile of the interest picker; [index] varies the tile heights. */
internal fun LearningTopic.asInterest(index: Int): InterestTopic {
    val heights = listOf(160, 184, 168, 196)
    return InterestTopic(
        id = id,
        titleVi = title.ifBlank { id },
        titleEn = id.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
        subtitle = "",
        coverAsset = null,
        cardHeightDp = heights[index % heights.size],
    )
}

internal fun normalizeLegacyTopicIds(ids: List<String>, catalogIds: Set<String> = emptySet()): List<String> = ids.map { id ->
    if (id in catalogIds) return@map id
    when (id) {
        "food_coffee" -> "food"
        "daily_life" -> "daily"
        "nature" -> "camping"
        else -> id
    }
}.distinct()
