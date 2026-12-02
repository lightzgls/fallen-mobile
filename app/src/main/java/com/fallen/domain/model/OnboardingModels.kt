package com.fallen.domain.model

import java.util.Locale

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
    val customTopics: List<String> = emptyList(),
    val skipped: Boolean = false,
    val completed: Boolean = false,
) {
    val totalSelectedCount: Int get() = selectedTopicIds.size + customTopics.size
    val hasSelection: Boolean get() = totalSelectedCount > 0

    fun allTopicLabels(catalog: List<InterestTopic> = DefaultInterestTopics): List<String> {
        val byId = catalog.associateBy(InterestTopic::id)
        return selectedTopicIds.mapNotNull { byId[it]?.titleVi } + customTopics
    }
}

internal val DefaultInterestTopics: List<InterestTopic> = listOf(
    InterestTopic("travel", "Du lịch", "Travel", "Sân bay, khách sạn, hỏi đường", "9b86b.png", 196),
    InterestTopic("daily_life", "Giao tiếp hàng ngày", "Daily Life", "Trò chuyện, thói quen, gia đình", null, 156),
    InterestTopic("food_coffee", "Ẩm thực & Cà phê", "Food & Coffee", "Gọi món, hương vị, nấu ăn", "418d4.png", 204),
    InterestTopic("work", "Công việc & Văn phòng", "Work & Office", "Họp nhóm, email, phỏng vấn", null, 168),
    InterestTopic("study_ielts", "Học tập & Thi cử", "Study & Exams", "Trường lớp, bài giảng, kỹ năng", "a1cb1.png", 188),
    InterestTopic("technology", "Công nghệ", "Technology", "Ứng dụng, thiết bị, mạng xã hội", null, 160),
    InterestTopic("movies_music", "Phim ảnh & Âm nhạc", "Movies & Music", "Giải trí, cảm xúc, đánh giá", "d9128.png", 192),
    InterestTopic("health_fitness", "Sức khỏe & Thể thao", "Health & Fitness", "Tập luyện, nghỉ ngơi, khám bệnh", null, 164),
    InterestTopic("shopping", "Mua sắm", "Shopping", "Giá cả, kích cỡ, thanh toán", "8f641.png", 184),
    InterestTopic("nature", "Thiên nhiên & Thời tiết", "Nature & Weather", "Môi trường, khí hậu, cảnh đẹp", null, 156),
)

internal object InterestInputNormalizer {
    const val MAX_TOPIC_LENGTH = 40
    private val whitespace = Regex("\\s+")

    sealed interface Result {
        data object Blank : Result
        data object TooLong : Result
        data class MatchesPreset(val topic: InterestTopic) : Result
        data object Duplicate : Result
        data class Valid(val normalized: String) : Result
    }

    fun validate(
        raw: String,
        existingCustomTopics: List<String>,
        catalog: List<InterestTopic> = DefaultInterestTopics,
    ): Result {
        val normalized = raw.trim().replace(whitespace, " ")
        if (normalized.isEmpty()) return Result.Blank
        if (normalized.length > MAX_TOPIC_LENGTH) return Result.TooLong
        val key = normalized.lowercase(Locale.ROOT)
        catalog.firstOrNull {
            it.titleVi.lowercase(Locale.ROOT) == key || it.titleEn.lowercase(Locale.ROOT) == key
        }?.let { return Result.MatchesPreset(it) }
        if (existingCustomTopics.any { it.lowercase(Locale.ROOT) == key }) return Result.Duplicate
        return Result.Valid(normalized)
    }
}
