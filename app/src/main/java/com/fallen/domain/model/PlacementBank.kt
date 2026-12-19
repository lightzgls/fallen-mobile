package com.fallen.domain.model

/**
 * The placement test: twelve words in context, four per level. The questions, the key and the
 * thresholds match `en-vocab-v2` on the backend, so levels estimated by earlier versions still compare.
 */
internal object PlacementBank {
    val test = PlacementTestPack(
        version = "en-vocab-v2",
        questions = listOf(
            PlacementQuestion(
                id = "milk-drink",
                targetLevel = CefrLevel.A1,
                prompt = "Mai puts cold milk in her coffee.",
                targetWord = "milk",
                options = listOf("đường", "sữa", "muối", "nước chanh"),
                correctIndex = 1,
            ),
            PlacementQuestion(
                id = "ticket-travel",
                targetLevel = CefrLevel.A1,
                prompt = "You need a ticket to take this train.",
                targetWord = "ticket",
                options = listOf("bản đồ", "chìa khóa", "túi xách", "vé"),
                correctIndex = 3,
            ),
            PlacementQuestion(
                id = "breakfast-meal",
                targetLevel = CefrLevel.A1,
                prompt = "I eat breakfast before I leave for school in the morning.",
                targetWord = "breakfast",
                options = listOf("bữa sáng", "bữa trưa", "bữa tối", "món tráng miệng"),
                correctIndex = 0,
            ),
            PlacementQuestion(
                id = "map-navigation",
                targetLevel = CefrLevel.A1,
                prompt = "Can you show me our hotel on the map?",
                targetWord = "map",
                options = listOf("hộ chiếu", "tờ hóa đơn", "bản đồ", "thực đơn"),
                correctIndex = 2,
            ),
            PlacementQuestion(
                id = "luggage-travel",
                targetLevel = CefrLevel.A2,
                prompt = "We left our luggage at the hotel and went out for lunch.",
                targetWord = "luggage",
                options = listOf("lịch trình", "đồ ăn mang đi", "hành lý", "tiền lẻ"),
                correctIndex = 2,
            ),
            PlacementQuestion(
                id = "laundry-clothes",
                targetLevel = CefrLevel.A2,
                prompt = "I do the laundry every Sunday afternoon.",
                targetWord = "do the laundry",
                options = listOf("giặt quần áo", "rửa bát", "dọn phòng", "đi mua đồ"),
                correctIndex = 0,
            ),
            PlacementQuestion(
                id = "spicy-taste",
                targetLevel = CefrLevel.A2,
                prompt = "I tried the soup, but it was too spicy for me.",
                targetWord = "spicy",
                options = listOf("nguội", "chua", "nhạt", "cay"),
                correctIndex = 3,
            ),
            PlacementQuestion(
                id = "timetable-classes",
                targetLevel = CefrLevel.A2,
                prompt = "Check the timetable to see when the English class starts.",
                targetWord = "timetable",
                options = listOf("danh sách học sinh", "thời khóa biểu", "bảng điểm", "giấy xin phép nghỉ học"),
                correctIndex = 1,
            ),
            PlacementQuestion(
                id = "deadline-school",
                targetLevel = CefrLevel.B1,
                prompt = "We need to finish the project by Monday's deadline.",
                targetWord = "deadline",
                options = listOf("đề bài", "lịch họp", "hạn chót", "điểm số"),
                correctIndex = 2,
            ),
            PlacementQuestion(
                id = "portion-food",
                targetLevel = CefrLevel.B1,
                prompt = "I ordered a smaller portion of rice this time.",
                targetWord = "portion",
                options = listOf("dụng cụ nấu ăn", "khẩu phần", "món ăn kèm", "gia vị"),
                correctIndex = 1,
            ),
            PlacementQuestion(
                id = "destination-travel",
                targetLevel = CefrLevel.B1,
                prompt = "We changed trains in Hue, but our final destination was Da Nang.",
                targetWord = "destination",
                options = listOf("nơi khởi hành", "điểm đổi tàu", "giờ khởi hành", "điểm đến"),
                correctIndex = 3,
            ),
            PlacementQuestion(
                id = "commute-daily",
                targetLevel = CefrLevel.B1,
                prompt = "My commute takes about forty minutes by bus.",
                targetWord = "commute",
                options = listOf("việc đi lại giữa nhà và nơi làm việc", "chuyến du lịch cuối tuần", "việc đi mua đồ", "chuyến công tác"),
                correctIndex = 0,
            ),
        ),
    )
}
