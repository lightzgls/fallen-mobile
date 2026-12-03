package com.fallen.data.store

import com.fallen.data.local.dictionary.SampleDictionary
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.port.RecommendationRepository

internal class SampleRecommendationRepository(
    private val clock: () -> Long = System::currentTimeMillis,
) : RecommendationRepository {
    private val release = SampleDictionary.releaseId

    override suspend fun fetchSession(owner: String, profile: LearnerProfile): RecommendedSession {
        val level = profile.level ?: CefrLevel.A1
        val topicId = profile.selectedTopicIds.firstOrNull() ?: "travel"
        val topicLabel = DefaultInterestTopics.firstOrNull { it.id == topicId }?.titleVi ?: "Du lịch"
        val items = when (level) {
            CefrLevel.A1 -> a1Pool(topicId)
            CefrLevel.A2 -> a2Pool(topicId)
            CefrLevel.B1 -> b1Pool(topicId)
        }
        return RecommendedSession(
            id = "sample-$topicId-${level.code.lowercase()}",
            title = "Buổi học · $topicLabel",
            topicId = topicId,
            topicLabel = topicLabel,
            level = level,
            releaseId = release,
            items = items,
            generatedAtMillis = clock(),
        )
    }

    private fun a1Pool(topicId: String): List<RecommendedWordItem> = when (topicId) {
        "food_coffee" -> listOf(
            item("coffee", "coffee", "coffee-meaning", "noun", "cà phê", "I drink coffee every morning.", "Tôi uống cà phê mỗi sáng.", "/ˈkɒfi/", CefrLevel.A1, "418d4.png"),
            item("menu", "menu", "menu-meaning", "noun", "thực đơn", "May I see the menu, please?", "Cho tôi xem thực đơn được không?", "/ˈmenjuː/", CefrLevel.A1, "9b86b.png"),
            item("water", "water", "water-meaning", "noun", "nước", "Can I have a glass of water?", "Cho tôi một ly nước được không?", "/ˈwɔːtə/", CefrLevel.A1),
            item("bread", "bread", "bread-meaning", "noun", "bánh mì", "We buy fresh bread for breakfast.", "Chúng tôi mua bánh mì tươi cho bữa sáng.", "/bred/", CefrLevel.A1),
            item("breakfast", "breakfast", "breakfast-meaning", "noun", "bữa sáng", "Breakfast is served at seven.", "Bữa sáng được phục vụ lúc bảy giờ.", "/ˈbrekfəst/", CefrLevel.A1),
            item("apple", "apple", "apple-meaning", "noun", "quả táo", "She eats an apple after lunch.", "Cô ấy ăn một quả táo sau bữa trưa.", "/ˈæpəl/", CefrLevel.A1),
            item("kitchen", "kitchen", "kitchen-meaning", "noun", "nhà bếp", "Dinner is ready in the kitchen.", "Bữa tối đã sẵn sàng trong bếp.", "/ˈkɪtʃɪn/", CefrLevel.A1),
            item("food", "food", "food-meaning", "noun", "thức ăn", "The local food here is delicious.", "Đồ ăn địa phương ở đây rất ngon.", "/fuːd/", CefrLevel.A1),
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
        "study_ielts" -> listOf(
            item("book", "book", "book-noun", "noun", "sách", "I borrowed a book from the library.", "Tôi mượn một quyển sách ở thư viện.", "/bʊk/", CefrLevel.A2, "a1cb1.png"),
            item("learn", "learn", "learn-meaning", "verb", "học", "We learn new words every day.", "Chúng tôi học từ mới mỗi ngày.", "/lɜːn/", CefrLevel.A2, "9b86b.png"),
            item("question", "question", "question-meaning", "noun", "câu hỏi", "Please read each question carefully.", "Hãy đọc kỹ từng câu hỏi.", "/ˈkwestʃən/", CefrLevel.A2),
            item("answer", "answer", "answer-meaning", "noun", "câu trả lời", "Check your answer at the end.", "Kiểm tra câu trả lời ở cuối bài.", "/ˈɑːnsə/", CefrLevel.A2),
            item("read", "read", "read-meaning", "verb", "đọc", "Read the short passage twice.", "Đọc đoạn văn ngắn hai lần.", "/riːd/", CefrLevel.A2),
            item("write", "write", "write-meaning", "verb", "viết", "Write a summary in five lines.", "Viết tóm tắt trong năm dòng.", "/raɪt/", CefrLevel.A2),
            item("listen", "listen", "listen-meaning", "verb", "lắng nghe", "Listen closely to the audio clip.", "Lắng nghe kỹ đoạn âm thanh.", "/ˈlɪsən/", CefrLevel.A2),
            item("speak", "speak", "speak-meaning", "verb", "nói", "Speak clearly during the interview.", "Nói rõ ràng trong buổi phỏng vấn.", "/spiːk/", CefrLevel.A2),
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
        "work" -> listOf(
            item("bank", "bank", "bank-meaning", "noun", "ngân hàng", "I opened an account at the bank.", "Tôi đã mở tài khoản ở ngân hàng.", "/bæŋk/", CefrLevel.B1, "d9128.png"),
            item("deadline", "deadline", "deadline-meaning", "noun", "hạn chót", "We must meet Friday's deadline.", "Chúng ta phải kịp hạn chót thứ Sáu.", "/ˈdedlaɪn/", CefrLevel.B1, "8f641.png"),
            item("schedule", "schedule", "schedule-meaning", "noun", "lịch trình", "Let's review next week's schedule.", "Hãy xem lại lịch trình tuần tới.", "/ˈʃedjuːl/", CefrLevel.B1),
            item("collaborate", "collaborate", "collaborate-meaning", "verb", "cộng tác", "Two teams collaborate on the launch.", "Hai nhóm cộng tác cho đợt ra mắt.", "/kəˈlæbəreɪt/", CefrLevel.B1),
            item("negotiate", "negotiate", "negotiate-meaning", "verb", "đàm phán", "They negotiated a fair contract.", "Họ đã đàm phán một hợp đồng công bằng.", "/nɪˈɡəʊʃieɪt/", CefrLevel.B1),
            item("proposal", "proposal", "proposal-meaning", "noun", "đề xuất", "She presented a clear proposal.", "Cô ấy trình bày một đề xuất rõ ràng.", "/prəˈpəʊzəl/", CefrLevel.B1),
            item("feedback", "feedback", "feedback-meaning", "noun", "phản hồi", "Client feedback was very positive.", "Phản hồi của khách hàng rất tích cực.", "/ˈfiːdbæk/", CefrLevel.B1),
            item("priority", "priority", "priority-meaning", "noun", "ưu tiên", "Quality remains our top priority.", "Chất lượng vẫn là ưu tiên hàng đầu.", "/praɪˈɒrəti/", CefrLevel.B1),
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
}
