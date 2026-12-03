package com.fallen.data.store

import com.fallen.data.local.dictionary.SampleDictionary
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.RecommendationRepository

internal class SampleRecommendationRepository(
    private val clock: () -> Long = System::currentTimeMillis,
) : RecommendationRepository {
    private val release = SampleDictionary.releaseId

    override suspend fun fetchSession(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
    ): RecommendedSession {
        val baseLevel = profile.level ?: CefrLevel.A1
        val normalizedTopics = normalizeLegacyTopicIds(profile.selectedTopicIds)
        val topicId = normalizedTopics.firstOrNull() ?: "travel"
        val topicLabel = DefaultInterestTopics.firstOrNull { it.id == topicId }?.titleVi ?: "Du lịch"

        if (!feedback.hasHistory) {
            return RecommendedSession(
                id = "sample-$topicId-${baseLevel.code.lowercase()}",
                title = "Buổi học · $topicLabel",
                topicId = topicId,
                topicLabel = topicLabel,
                level = baseLevel,
                releaseId = release,
                items = poolFor(baseLevel, topicId),
                generatedAtMillis = clock(),
                effectiveLevel = baseLevel,
                adaptationSummary = null,
            )
        }

        val effectiveLevel = selectEffectiveLevel(baseLevel, feedback)
        val levelAdjusted = effectiveLevel != baseLevel
        val steppedUp = effectiveLevel.ordinal > baseLevel.ordinal
        val steppedDown = effectiveLevel.ordinal < baseLevel.ordinal

        val primary = poolFor(effectiveLevel, topicId)
        val supplemental = supplementalPool(effectiveLevel)
        val allKnown = (
            primary +
                supplemental +
                CefrLevel.entries.flatMap { level -> poolFor(level, topicId) + supplementalPool(level) }
            ).associateBy(RecommendedWordItem::wordId)

        val selected = mutableListOf<RecommendedWordItem>()
        val selectedIds = mutableSetOf<String>()

        val reinforced = feedback.forgottenWordIds
            .mapNotNull { id -> allKnown[id] }
            .distinctBy(RecommendedWordItem::wordId)
            .take(MAX_REINFORCED_WORDS)
        for (word in reinforced) {
            selected += word.copy(isChallenge = false)
            selectedIds += word.wordId
        }

        val candidates = (primary + supplemental).distinctBy(RecommendedWordItem::wordId)
        for (candidate in candidates) {
            if (selected.size >= TARGET_SESSION_SIZE) break
            if (candidate.wordId in selectedIds || candidate.wordId in feedback.masteredWordIds) continue
            selected += candidate.copy(isChallenge = steppedUp)
            selectedIds += candidate.wordId
        }
        for (candidate in candidates) {
            if (selected.size >= TARGET_SESSION_SIZE) break
            if (candidate.wordId in selectedIds) continue
            selected += candidate.copy(isChallenge = steppedUp)
            selectedIds += candidate.wordId
        }

        if (selected.none { !it.image.isNullOrBlank() }) {
            val illustrated = candidates.firstOrNull { !it.image.isNullOrBlank() && it.wordId !in selectedIds }
            val replaceIndex = selected.indexOfLast { it.wordId !in reinforced.map(RecommendedWordItem::wordId) }
            if (illustrated != null && replaceIndex >= 0) {
                selected[replaceIndex] = illustrated.copy(isChallenge = steppedUp)
            }
        }

        val finalItems = selected.take(TARGET_SESSION_SIZE)
        val reinforcedIds = reinforced.map(RecommendedWordItem::wordId)
        val challengeIds = finalItems.filter(RecommendedWordItem::isChallenge).map(RecommendedWordItem::wordId)
        val reason = buildReasonLabel(
            reinforcedCount = reinforcedIds.size,
            effectiveLevel = effectiveLevel,
            steppedUp = steppedUp,
            steppedDown = steppedDown,
        )

        return RecommendedSession(
            id = "sample-$topicId-${effectiveLevel.code.lowercase()}-v${feedback.completedSessionCount + 1}",
            title = "Buổi học · $topicLabel",
            topicId = topicId,
            topicLabel = topicLabel,
            level = baseLevel,
            releaseId = release,
            items = finalItems,
            generatedAtMillis = clock(),
            effectiveLevel = effectiveLevel,
            adaptationSummary = AdaptationSummary(
                reasonLabel = reason,
                reinforcedWordIds = reinforcedIds,
                challengeWordIds = challengeIds,
                effectiveLevel = effectiveLevel,
                levelAdjusted = levelAdjusted,
            ),
        )
    }

    private fun selectEffectiveLevel(
        baseLevel: CefrLevel,
        feedback: AdaptiveFeedbackSnapshot,
    ): CefrLevel {
        val accuracy = feedback.recentAccuracyPercent ?: return baseLevel
        return when {
            accuracy >= 85 && feedback.forgottenWordIds.isEmpty() ->
                CefrLevel.entries.getOrElse(baseLevel.ordinal + 1) { baseLevel }
            accuracy <= 50 ->
                CefrLevel.entries.getOrElse(baseLevel.ordinal - 1) { baseLevel }
            else -> baseLevel
        }
    }

    private fun buildReasonLabel(
        reinforcedCount: Int,
        effectiveLevel: CefrLevel,
        steppedUp: Boolean,
        steppedDown: Boolean,
    ): String = when {
        reinforcedCount > 0 && steppedDown ->
            "Điều chỉnh từ buổi trước · Ôn lại $reinforcedCount từ chưa nhớ · Hạ về ${effectiveLevel.code}"
        reinforcedCount > 0 ->
            "Điều chỉnh từ buổi trước · Ôn lại $reinforcedCount từ chưa nhớ"
        steppedUp ->
            "Điều chỉnh từ buổi trước · Tăng độ khó lên ${effectiveLevel.code}"
        steppedDown ->
            "Điều chỉnh từ buổi trước · Điều chỉnh về ${effectiveLevel.code}"
        else ->
            "Điều chỉnh từ buổi trước · Cập nhật từ mới phù hợp hơn"
    }

    private fun poolFor(level: CefrLevel, topicId: String): List<RecommendedWordItem> = when (level) {
        CefrLevel.A1 -> a1Pool(topicId)
        CefrLevel.A2 -> a2Pool(topicId)
        CefrLevel.B1 -> b1Pool(topicId)
    }

    private fun a1Pool(topicId: String): List<RecommendedWordItem> = when (topicId) {
        "food" -> listOf(
            item("coffee", "coffee", "coffee-meaning", "noun", "cà phê", "I drink coffee every morning.", "Tôi uống cà phê mỗi sáng.", "/ˈkɒfi/", CefrLevel.A1, "418d4.png"),
            item("menu", "menu", "menu-meaning", "noun", "thực đơn", "May I see the menu, please?", "Cho tôi xem thực đơn được không?", "/ˈmenjuː/", CefrLevel.A1, "9b86b.png"),
            item("water", "water", "water-meaning", "noun", "nước", "Can I have a glass of water?", "Cho tôi một ly nước được không?", "/ˈwɔːtə/", CefrLevel.A1),
            item("bread", "bread", "bread-meaning", "noun", "bánh mì", "We buy fresh bread for breakfast.", "Chúng tôi mua bánh mì tươi cho bữa sáng.", "/bred/", CefrLevel.A1),
            item("breakfast", "breakfast", "breakfast-meaning", "noun", "bữa sáng", "Breakfast is served at seven.", "Bữa sáng được phục vụ lúc bảy giờ.", "/ˈbrekfəst/", CefrLevel.A1),
            item("apple", "apple", "apple-meaning", "noun", "quả táo", "She eats an apple after lunch.", "Cô ấy ăn một quả táo sau bữa trưa.", "/ˈæpəl/", CefrLevel.A1),
            item("kitchen", "kitchen", "kitchen-meaning", "noun", "nhà bếp", "Dinner is ready in the kitchen.", "Bữa tối đã sẵn sàng trong bếp.", "/ˈkɪtʃɪn/", CefrLevel.A1),
            item("food", "food", "food-meaning", "noun", "thức ăn", "The local food here is delicious.", "Đồ ăn địa phương ở đây rất ngon.", "/fuːd/", CefrLevel.A1),
        )
        "daily" -> listOf(
            item("morning", "morning", "morning-meaning", "noun", "buổi sáng", "We leave early in the morning.", "Chúng tôi rời đi vào sáng sớm.", "/ˈmɔːnɪŋ/", CefrLevel.A1, "d9128.png"),
            item("coffee", "coffee", "coffee-meaning", "noun", "cà phê", "I make coffee before work.", "Tôi pha cà phê trước giờ làm.", "/ˈkɒfi/", CefrLevel.A1, "418d4.png"),
            item("family", "family", "family-meaning", "noun", "gia đình", "My family eats dinner together.", "Gia đình tôi ăn tối cùng nhau.", "/ˈfæməli/", CefrLevel.A1),
            item("water", "water", "water-meaning", "noun", "nước", "Drink plenty of water every day.", "Hãy uống nhiều nước mỗi ngày.", "/ˈwɔːtə/", CefrLevel.A1),
            item("house", "house", "house-meaning", "noun", "ngôi nhà", "Our house is near the park.", "Nhà chúng tôi ở gần công viên.", "/haʊs/", CefrLevel.A1),
            item("walk", "walk", "walk-meaning", "verb", "đi bộ", "I walk to the market daily.", "Tôi đi bộ ra chợ hằng ngày.", "/wɔːk/", CefrLevel.A1),
            item("sleep", "sleep", "sleep-meaning", "verb", "ngủ", "She goes to sleep at ten.", "Cô ấy đi ngủ lúc mười giờ.", "/sliːp/", CefrLevel.A1),
            item("friend", "friend", "friend-meaning", "noun", "bạn bè", "I call my friend after school.", "Tôi gọi cho bạn sau giờ học.", "/frend/", CefrLevel.A1),
        )
        else -> listOf(
            item("ticket", "ticket", "ticket-meaning", "noun", "vé", "I bought a train ticket.", "Tôi đã mua vé tàu.", "/ˈtɪkɪt/", CefrLevel.A1, "9b86b.png"),
            item("coffee", "coffee", "coffee-meaning", "noun", "cà phê", "I want a hot coffee.", "Tôi muốn một ly cà phê nóng.", "/ˈkɒfi/", CefrLevel.A1, "418d4.png"),
            item("station", "station", "station-meaning", "noun", "nhà ga", "Meet me at the station.", "Gặp tôi ở nhà ga nhé.", "/ˈsteɪʃən/", CefrLevel.A1),
            item("bus", "bus", "bus-meaning", "noun", "xe buýt", "The bus stops near my house.", "Xe buýt dừng gần nhà tôi.", "/bʌs/", CefrLevel.A1),
            item("train", "train", "train-meaning", "noun", "tàu hỏa", "The train is fast and clean.", "Tàu hỏa nhanh và sạch sẽ.", "/treɪn/", CefrLevel.A1),
            item("map", "map", "map-meaning", "noun", "bản đồ", "Let's check the city map.", "Hãy xem bản đồ thành phố.", "/mæp/", CefrLevel.A1),
            item("water", "water", "water-meaning", "noun", "nước", "Can I have a glass of water?", "Cho tôi một ly nước được không?", "/ˈwɔːtə/", CefrLevel.A1),
            item("morning", "morning", "morning-meaning", "noun", "buổi sáng", "We leave early in the morning.", "Chúng tôi rời đi vào sáng sớm.", "/ˈmɔːnɪŋ/", CefrLevel.A1),
        )
    }

    private fun a2Pool(topicId: String): List<RecommendedWordItem> = when (topicId) {
        "camping" -> listOf(
            item("tent", "tent", "tent-meaning", "noun", "lều cắm trại", "We set up the tent near the lake.", "Chúng tôi dựng lều gần hồ.", "/tent/", CefrLevel.A2, "a1cb1.png"),
            item("lantern", "lantern", "lantern-meaning", "noun", "đèn lồng", "Hang the lantern outside the tent.", "Treo đèn lồng bên ngoài lều.", "/ˈlæntən/", CefrLevel.A2, "9b86b.png"),
            item("trail", "trail", "trail-meaning", "noun", "đường mòn", "Follow the forest trail back down.", "Đi theo đường mòn trong rừng xuống núi.", "/treɪl/", CefrLevel.A2),
            item("campfire", "campfire", "campfire-meaning", "noun", "lửa trại", "Everyone sang around the campfire.", "Mọi người hát quanh lửa trại.", "/ˈkæmpfaɪə/", CefrLevel.A2),
            item("backpack", "backpack", "backpack-meaning", "noun", "ba lô", "Pack warm clothes inside your backpack.", "Xếp quần áo ấm vào ba lô.", "/ˈbækpæk/", CefrLevel.A2),
            item("compass", "compass", "compass-meaning", "noun", "la bàn", "Bring a compass for the hike.", "Mang theo la bàn cho chuyến leo núi.", "/ˈkʌmpəs/", CefrLevel.A2),
            item("weather", "weather", "weather-meaning", "noun", "thời tiết", "Check the weather before camping.", "Kiểm tra thời tiết trước khi cắm trại.", "/ˈweðə/", CefrLevel.A2),
            item("shelter", "shelter", "shelter-meaning", "noun", "chỗ trú ẩn", "The wooden cabin gave us shelter.", "Căn nhà gỗ cho chúng tôi chỗ trú.", "/ˈʃeltə/", CefrLevel.A2),
        )
        else -> listOf(
            item("journey", "journey", "journey-meaning", "noun", "hành trình", "The journey took three hours.", "Chuyến đi mất ba tiếng.", "/ˈdʒɜːni/", CefrLevel.A2, "9b86b.png"),
            item("book", "book", "book-meaning", "verb", "đặt chỗ", "We booked a table for two.", "Chúng tôi đã đặt bàn cho hai người.", "/bʊk/", CefrLevel.A2, "a1cb1.png"),
            item("reservation", "reservation", "reservation-meaning", "noun", "sự đặt trước", "I have a reservation at seven.", "Tôi đã đặt chỗ lúc bảy giờ.", "/ˌrezəˈveɪʃən/", CefrLevel.A2),
            item("available", "available", "available-meaning", "adjective", "có sẵn", "Tickets are still available.", "Vé vẫn còn.", "/əˈveɪləbəl/", CefrLevel.A2),
            item("depart", "depart", "depart-meaning", "verb", "khởi hành", "The train departs at nine.", "Tàu khởi hành lúc chín giờ.", "/dɪˈpɑːt/", CefrLevel.A2),
            item("return", "return", "return-meaning", "verb", "trở về", "We will return on Sunday.", "Chúng tôi sẽ trở về vào Chủ nhật.", "/rɪˈtɜːn/", CefrLevel.A2),
            item("luggage", "luggage", "luggage-meaning", "noun", "hành lý", "Keep your luggage close to you.", "Giữ hành lý ở gần bạn.", "/ˈlʌɡɪdʒ/", CefrLevel.A2),
            item("platform", "platform", "platform-meaning", "noun", "sân ga", "Wait on platform four.", "Đợi ở sân ga số bốn.", "/ˈplætfɔːm/", CefrLevel.A2),
        )
    }

    private fun b1Pool(topicId: String): List<RecommendedWordItem> = when (topicId) {
        "daily" -> listOf(
            item("routine", "routine", "routine-meaning", "noun", "thói quen hằng ngày", "A morning routine keeps me focused.", "Thói quen buổi sáng giúp tôi tập trung.", "/ruːˈtiːn/", CefrLevel.B1, "d9128.png"),
            item("priority", "priority", "priority-meaning", "noun", "ưu tiên", "Health remains our top priority.", "Sức khỏe vẫn là ưu tiên hàng đầu.", "/praɪˈɒrəti/", CefrLevel.B1, "8f641.png"),
            item("schedule", "schedule", "schedule-meaning", "noun", "lịch trình", "Let's review next week's schedule.", "Hãy xem lại lịch trình tuần tới.", "/ˈʃedjuːl/", CefrLevel.B1),
            item("balance", "balance", "balance-meaning", "noun", "sự cân bằng", "She tries to keep work-life balance.", "Cô ấy cố giữ cân bằng công việc và cuộc sống.", "/ˈbæləns/", CefrLevel.B1),
            item("habit", "habit", "habit-meaning", "noun", "thói quen", "Reading daily is a healthy habit.", "Đọc sách mỗi ngày là thói quen tốt.", "/ˈhæbɪt/", CefrLevel.B1),
            item("errand", "errand", "errand-meaning", "noun", "việc vặt ngoài phố", "He ran a quick errand after lunch.", "Anh ấy đi giải quyết vài việc lặt vặt sau bữa trưa.", "/ˈerənd/", CefrLevel.B1),
            item("neighborhood", "neighborhood", "neighborhood-meaning", "noun", "khu phố", "Our neighborhood is peaceful at night.", "Khu phố của chúng tôi yên tĩnh vào ban đêm.", "/ˈneɪbəhʊd/", CefrLevel.B1),
            item("manage", "manage", "manage-meaning", "verb", "xoay xở / quản lý", "We manage our household budget carefully.", "Chúng tôi quản lý ngân sách gia đình cẩn thận.", "/ˈmænɪdʒ/", CefrLevel.B1),
        )
        else -> listOf(
            item("itinerary", "itinerary", "itinerary-meaning", "noun", "lịch trình chi tiết", "Our itinerary covers three coastal towns.", "Lịch trình của chúng tôi đi qua ba thị trấn ven biển.", "/aɪˈtɪnərəri/", CefrLevel.B1, "9b86b.png"),
            item("accommodation", "accommodation", "accommodation-meaning", "noun", "chỗ ở", "We arranged accommodation near the old quarter.", "Chúng tôi đã sắp xếp chỗ ở gần phố cổ.", "/əˌkɒməˈdeɪʃən/", CefrLevel.B1, "d9128.png"),
            item("bank", "bank", "bank-river", "noun", "bờ sông", "We sat on the river bank at sunset.", "Chúng tôi ngồi trên bờ sông lúc hoàng hôn.", "/bæŋk/", CefrLevel.B1),
            item("excursion", "excursion", "excursion-meaning", "noun", "chuyến tham quan ngắn", "The afternoon excursion includes a boat ride.", "Chuyến tham quan buổi chiều gồm đi thuyền.", "/ɪkˈskɜːʃən/", CefrLevel.B1),
            item("confirmation", "confirmation", "confirmation-meaning", "noun", "xác nhận đặt chỗ", "Keep your booking confirmation handy.", "Hãy giữ sẵn xác nhận đặt chỗ của bạn.", "/ˌkɒnfəˈmeɪʃən/", CefrLevel.B1),
            item("commute", "commute", "commute-meaning", "verb", "đi lại hằng ngày", "Many residents commute by ferry.", "Nhiều cư dân đi lại hằng ngày bằng phà.", "/kəˈmjuːt/", CefrLevel.B1),
            item("transfer", "transfer", "transfer-meaning", "noun", "chặng trung chuyển", "Airport transfer takes forty minutes.", "Chặng trung chuyển từ sân bay mất bốn mươi phút.", "/ˈtrænsfɜː/", CefrLevel.B1),
            item("request", "request", "request-meaning", "verb", "yêu cầu", "Guests may request a quiet room.", "Khách có thể yêu cầu một phòng yên tĩnh.", "/rɪˈkwest/", CefrLevel.B1),
        )
    }

    private fun supplementalPool(level: CefrLevel): List<RecommendedWordItem> = when (level) {
        CefrLevel.A1 -> listOf(
            item("hotel", "hotel", "hotel-meaning", "noun", "khách sạn", "Our hotel is next to the station.", "Khách sạn của chúng tôi ở cạnh nhà ga.", "/həʊˈtel/", CefrLevel.A1, "8f641.png"),
            item("street", "street", "street-meaning", "noun", "con đường", "Cross the street carefully.", "Hãy sang đường cẩn thận.", "/striːt/", CefrLevel.A1),
            item("bag", "bag", "bag-meaning", "noun", "túi xách", "Put the map inside your bag.", "Hãy cất bản đồ vào trong túi.", "/bæɡ/", CefrLevel.A1),
            item("clock", "clock", "clock-meaning", "noun", "đồng hồ", "Check the clock before leaving.", "Xem đồng hồ trước khi rời đi.", "/klɒk/", CefrLevel.A1),
            item("tea", "tea", "tea-meaning", "noun", "trà", "Would you like some hot tea?", "Bạn có muốn uống chút trà nóng không?", "/tiː/", CefrLevel.A1, "418d4.png"),
        )
        CefrLevel.A2 -> listOf(
            item("arrival", "arrival", "arrival-meaning", "noun", "sự đến nơi", "Our arrival time is eight thirty.", "Giờ đến của chúng tôi là tám giờ rưỡi.", "/əˈraɪvəl/", CefrLevel.A2, "8f641.png"),
            item("delay", "delay", "delay-meaning", "noun", "sự chậm trễ", "The flight had a short delay.", "Chuyến bay bị chậm một chút.", "/dɪˈleɪ/", CefrLevel.A2),
            item("guide", "guide", "guide-meaning", "noun", "hướng dẫn viên", "The local guide showed us the temple.", "Hướng dẫn viên địa phương dẫn chúng tôi xem ngôi đền.", "/ɡaɪd/", CefrLevel.A2),
            item("currency", "currency", "currency-meaning", "noun", "tiền tệ", "Exchange currency at the airport counter.", "Đổi tiền tại quầy ở sân bay.", "/ˈkʌrənsi/", CefrLevel.A2),
            item("receipt", "receipt", "receipt-meaning", "noun", "hóa đơn", "Keep the receipt after paying.", "Hãy giữ hóa đơn sau khi thanh toán.", "/rɪˈsiːt/", CefrLevel.A2, "d9128.png"),
        )
        CefrLevel.B1 -> listOf(
            item("destination", "destination", "destination-meaning", "noun", "điểm đến", "Hoi An was our final destination.", "Hội An là điểm đến cuối cùng của chúng tôi.", "/ˌdestɪˈneɪʃən/", CefrLevel.B1, "8f641.png"),
            item("hospitality", "hospitality", "hospitality-meaning", "noun", "lòng hiếu khách", "Travelers praised the warm hospitality.", "Du khách khen ngợi lòng hiếu khách nồng hậu.", "/ˌhɒspɪˈtæləti/", CefrLevel.B1),
            item("navigate", "navigate", "navigate-meaning", "verb", "định hướng", "We used offline maps to navigate the valley.", "Chúng tôi dùng bản đồ ngoại tuyến để định hướng thung lũng.", "/ˈnævɪɡeɪt/", CefrLevel.B1),
            item("flexible", "flexible", "flexible-meaning", "adjective", "linh hoạt", "Our travel dates are still flexible.", "Ngày đi của chúng tôi vẫn còn linh hoạt.", "/ˈfleksəbəl/", CefrLevel.B1),
            item("recommend", "recommend", "recommend-meaning", "verb", "đề xuất", "Locals recommend visiting before noon.", "Người dân địa phương khuyên nên ghé thăm trước trưa.", "/ˌrekəˈmend/", CefrLevel.B1, "d9128.png"),
        )
    }

    private fun item(
        wordId: String,
        spelling: String,
        meaningId: String,
        partOfSpeech: String,
        meaningText: String,
        example: String,
        translation: String,
        phonetic: String,
        level: CefrLevel,
        image: String? = null,
    ): RecommendedWordItem = RecommendedWordItem(
        wordId = wordId,
        wordVersion = 2,
        releaseId = release,
        spelling = spelling,
        phonetic = phonetic,
        meaningId = meaningId,
        partOfSpeech = partOfSpeech,
        meaningText = meaningText,
        example = example,
        translation = translation,
        image = image,
        level = level,
    )

    private companion object {
        const val TARGET_SESSION_SIZE = 8
        const val MAX_REINFORCED_WORDS = 4
    }
}
