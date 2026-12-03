# Kế hoạch cá nhân hóa học tập fallEN

**Cập nhật 27/11/2026.** File này theo dõi công việc của Android (`fallen-mobile`) và Firebase (`../fallEN`). Dùng mã hạng mục trong bảng để giao việc và bàn giao. Các hạng mục triển khai bên dưới đang chờ phân công.

## Bắt đầu chỉ với mã hạng mục

Người phân công có thể giao bằng một câu, ví dụ **“Làm `ONB-01` theo `fallen-mobile/PLAN.md`.”** Agent tự dựng lại bối cảnh từ repo và bảng chung theo thứ tự sau:

1. **Xác định đầu ra.** Đọc hàng được giao, các hạng mục phụ thuộc và tiêu chí nghiệm thu. Dùng [README Android](README.md), [luồng học](docs/learning-flows.md) và `../fallEN/docs/architecture.md` để tìm điểm nối trong mã.
2. **Tự kiểm kê theo bằng chứng.** Kiểm tra mã, test, diff và lịch sử Git trên nhánh nền cùng các nhánh đang làm có liên quan. Ghi tóm tắt vào hàng được giao gồm **đã có** và bằng chứng, **đang có người làm** và nhánh của họ, **còn thiếu** và phần mình sẽ làm. Nếu bảng và mã chưa khớp, xác minh bằng commit hoặc kiểm thử liên quan trước khi kết luận. Phần đã đủ tiêu chí được ghi nhận với bằng chứng. Phần đã có một nửa được tiếp tục từ mã hiện có.
3. **Tìm phần có thể làm độc lập.** Khi một đầu phụ thuộc còn dang dở, dùng hợp đồng hoặc dữ liệu mẫu đã thống nhất để làm phần độc lập. Ghi rõ phần tích hợp còn chờ trong bảng và kiểm tra với đầu thật trước khi đánh dấu `DONE`. Chỉ hỏi người phân công khi thiếu quyền truy cập hoặc còn một quyết định cần họ chốt để tiếp tục.

Sau bước kiểm kê, thực hiện mục bên dưới để kiểm tra trùng phạm vi và đăng ký nhánh trước khi sửa.

## Kiểm tra trùng việc trước khi bắt đầu

Quy trình này **bắt buộc trước khi sửa mã, mở rộng phạm vi hoặc giao việc cho agent khác**. Dùng bản `PLAN.md` trong checkout `fallen-mobile` dùng chung làm bảng phân công. Khi làm trong worktree riêng, đọc và cập nhật bảng chung để cập nhật có hiệu lực với mọi người.

1. **Xem ai đang làm gì.** Đọc tất cả hàng `DOING`, `VERIFY` và `BLOCKED` còn người phụ trách. Với các hàng liên quan, kiểm tra `git worktree list`, `git status --short --branch` và diff hoặc commit gần nhất ở nhánh đã ghi. Đối chiếu mã hạng mục, hành vi, file hoặc module và API/schema đang sửa. Hai hạng mục khác mã vẫn có thể trùng phạm vi.
2. **Xử lý phần trùng.** Công việc `DOING`, `VERIFY` hoặc `BLOCKED` có người phụ trách vẫn thuộc về người đó. Nếu phần định làm trùng, phối hợp để bàn giao hoặc tách một phần việc riêng và ghi rõ cách chia trong bảng. Trong lúc chưa thống nhất, chỉ khảo sát hoặc làm phần đã được giao và xác nhận độc lập.
3. **Ghi nhận người làm trước khi sửa.** Với hàng `TODO` đã được giao và xác nhận không trùng, đăng ký người phụ trách, thời điểm và phạm vi cụ thể như file, module hoặc API trên bảng chung. Làm đủ bước tạo và push nhánh ở mục tiếp theo rồi ghi nhánh remote và chuyển sang `DOING`. Nếu phát hiện hai người cùng nhận, người phân công chốt một người hoặc tách phạm vi trước khi tiếp tục.
4. **Cập nhật tiến độ và bàn giao trong cùng hàng.** Đọc bản mới nhất rồi sửa đúng hàng mình phụ trách. Ghi phần đã làm, phần còn lại và bằng chứng như commit, đường dẫn, lệnh kiểm thử hoặc kết quả đo. Khi bàn giao, ghi người nhận và phần việc còn lại để tránh có hai người tiếp tục cùng lúc.

| Trạng thái | Điều kiện |
|---|---|
| `TODO` | Còn việc và chưa có người bắt đầu. |
| `DOING` | Đã ghi người phụ trách và nhánh remote, công việc đang tiến hành. |
| `VERIFY` | Commit cần kiểm tra đã có trên remote, còn tiêu chí nghiệm thu cần kiểm tra. |
| `DONE` | Đã đạt tiêu chí nghiệm thu và ghi được bằng chứng. |
| `BLOCKED` | Có trở ngại cụ thể đang ngăn tiến độ. Ghi trở ngại và điều kiện để tiếp tục. |

## Tạo nhánh và push để kiểm tra

1. **Tạo nhánh riêng trước khi sửa.** Dùng nhánh nền đã thống nhất và đặt tên có mã hạng mục, ví dụ `feat/ml-01-dataset`. Nếu việc cần sửa ở cả Android và Firebase thì tạo nhánh ở mỗi repo. Khi nhận bàn giao, dùng nhánh đã ghi cho phần việc đó.
2. **Push ngay để mọi người thấy nhánh.** Xác nhận `origin` là remote của repo rồi chạy `git push -u origin HEAD` trên nhánh công việc. Ghi `repo + nhánh remote` hoặc link nhánh vào bảng chung cho từng repo. Đọc lại hàng trước khi sửa để xác nhận tên người và phạm vi.
3. **Push phần việc có thể kiểm tra.** Push sau mỗi mốc có commit dùng được và trước khi bàn giao hoặc đặt `VERIFY`. Xác nhận mã commit cần kiểm tra có trên remote, rồi ghi mã commit và kết quả kiểm thử vào bảng. Nếu push bị chặn, đánh dấu `BLOCKED`, ghi lý do và giữ thông tin về nhánh cùng commit hiện tại để tiếp tục khi có quyền truy cập.

## Phạm vi đã chốt

- Luồng chính là **chọn sở thích → tự chọn trình độ hoặc làm bài xếp lớp → nhận buổi học → điều chỉnh buổi sau**. Bản đầu thí điểm A1–B1. Chủ đề có thể chọn bằng thẻ hoặc nhập tiếng Việt hay tiếng Anh.
- Mô hình gợi ý chạy ở backend. Bản thử dùng **Multilingual E5 + FAISS** để tìm từng nghĩa trong kho từ theo chủ đề, rồi chọn nội dung vừa trình độ. Chủ đề người học tự nhập có thể hoạt động trực tiếp trên kho từ, kể cả khi Content Admin chưa tạo bộ từ cùng tên.
- Một buổi học đề xuất khoảng **8–12 từ hoặc cụm từ**. Flashcard dùng đúng nghĩa, ví dụ và phát âm. Ảnh tùy chọn, dùng vài ảnh mẫu cho demo. Màn Hôm nay tải gợi ý riêng và Android lưu buổi học gần nhất để mở lại khi mất mạng.
- Dữ liệu luyện tập điều chỉnh nội dung buổi sau. SRS hiện có tiếp tục xếp lịch ôn từng từ. Kết quả xếp lớp được cập nhật từ bài kiểm tra lại hoặc lựa chọn của người học.

## Đã có và đã kiểm tra

| Mã | Trạng thái | Bằng chứng và phạm vi |
|---|---|---|
| `BASE-01` | `DONE` | Android có tra cứu, Kho từ, flashcard, SRS và luồng khách. Có thể tái sử dụng các màn học hiện tại. [Luồng học](docs/learning-flows.md) và [README Android](README.md). |
| `BASE-02` | `DONE` | Firebase có từ điển theo phiên bản và dữ liệu tiến độ học. Tham chiếu `../fallEN/docs/architecture.md` và `../fallEN/README.md`. |
| `PERF-01` | `DONE` | Commit `fdb3694` ở nhánh Android `fix/pending-study-updates` có cùng mã nguồn với bản đã kiểm tra. Bộ từ hiển thị danh sách đã lưu khi đang chờ mạng, truy vấn SQLite đọc ít dữ liệu hơn và giọng đọc được khởi tạo sau khung hình đầu. Build, lint, 29 unit test và 12 ca kiểm thử Android đã qua. Lượt đo lại trên emulator cho thấy Bộ từ đọc cache trong khoảng 0,62 giây khi Firebase tắt. Lần gọi đầu khi Firebase vừa bật vẫn mất 7,35 giây. |

## Bảng phân công

| Mã | Phần việc | Repo hoặc phạm vi | Phụ thuộc | Trạng thái | Phụ trách / nhánh remote / cập nhật | Phạm vi cụ thể, bằng chứng hoặc việc còn lại |
|---|---|---|---|---|---|---|
| `ML-01` | 1 · Chuẩn bị dữ liệu và nhãn độ khó | `fallEN`, dữ liệu | — | `TODO` | — | Chốt tập thử, nguồn, quyền sử dụng và cách gắn nhãn cho từng nghĩa. |
| `ML-02` | 1 · Thử mô hình gợi ý theo chủ đề | `fallEN`, Python | `ML-01` | `TODO` | — | Chạy E5 + FAISS và đối chiếu kết quả với tìm từ khóa. |
| `ONB-01` | 2 · Màn chọn sở thích | `fallen-mobile`, Compose | — | `DONE` | `fallen-mobile: feat/onb-01-interests` (`b4dfa69`, 02/12/2026) | Đã gộp PR #2 vào `feat/onb-01-interests`. Màn chọn sở thích kiểu Pinterest (`InterestSelectionScreen`), lưu nháp theo owner (`OnboardingDraftStore`), mở lần đầu ở `LearningEntry` và chỉnh lại ở `SettingsScreen`. Đã qua build, lint, 35/35 unit test và kiểm thử UI trên `Pixel_6a`. |
| `LVL-01` | 3 · Nội dung và tiêu chí xếp lớp | `fallEN`, nội dung | — | `TODO` | — | Soạn ngân hàng câu hỏi A1–B1, duyệt nội dung và hiệu chỉnh ngưỡng. |
| `LVL-02` | 3 · Tự chọn mức và làm bài xếp lớp | `fallen-mobile` + `fallEN` | `ONB-01`, `LVL-01` cho nhánh làm bài | `VERIFY` | `fallen-mobile: feat/lvl-02-backend-sync` (03/12/2026) | Đã nối `LVL-02` với `fallen-backend` (`FirebasePlacementRepository`: `getEnglishLevelAssessment`, `estimateEnglishLevel`, `saveEnglishLevel` qua `CommandReceipts` có retry khi `CONFLICT`, và đồng bộ `getProfile().user.englishLevel` khi đăng nhập ở `LearningEntry`), hỗ trợ tùy chọn "Không biết" và fallback `SamplePlacementRepository` khi ngoại tuyến/Demo. Đã qua `:app:assembleDebug`, `:app:lintDebug` (0 lỗi), 56/56 unit test (17 bộ, gồm `FirebasePlacementRepositoryTest`) và 9/9 Android test trên `Pixel_6a(AVD) - 17` (`LevelPlacementJourneyTest` 3/3, `InterestSelectionJourneyTest` 2/2, `RecommendedSessionJourneyTest` 3/3, `AdaptiveSessionJourneyTest` 1/1). Còn chờ kiểm thử end-to-end trên Firebase Emulator / `fallEN` trước khi chốt `DONE`. |
| `SES-01` | 4 · Backend gợi ý và tạo phiên học | `fallEN`, Firebase + dịch vụ ML | `ML-02` | `TODO` | — | Chốt hợp đồng dữ liệu với `LVL-02` và `SES-02`. Trả đúng từ, nghĩa và phiên bản từ điển. |
| `SES-02` | 4 · Gợi ý ở Hôm nay và mở bài học | `fallen-mobile`, Compose | `SES-01`, `LVL-02` cho luồng tích hợp | `VERIFY` | `fallen-mobile: feat/ses-02-today-recommendations` (03/12/2026) | Đã triển khai hợp đồng phiên gợi ý (`RecommendedSessionModels`, `RecommendationPorts`), cache ngoại tuyến theo owner (`LocalRecommendedSessionCache`), nguồn mẫu phân biệt độ khó theo trình độ (`SampleRecommendationRepository`), thẻ gợi ý tải bất đồng bộ ở Hôm nay (`RecommendedSessionCard`), và mở flashcard đúng nghĩa + ảnh/văn bản ngoại tuyến (`LearningViewModel.startRecommendedSession`). Đã qua `:app:assembleDebug`, `:app:lintDebug` (0 lỗi), 46/46 unit test (gồm `SampleRecommendationRepositoryTest` 2/2, `RecommendedSessionControllerTest` 3/3) và 5/5 Android test trên `Pixel_6a(AVD) - 17` (`RecommendedSessionJourneyTest` 3/3, `ClearUiJourneyTest` 2/2). Còn chờ tích hợp callable `SES-01` trên `fallEN` trước khi chốt `DONE`. |
| `ADP-01` | 5 · Điều chỉnh buổi sau từ kết quả học | `fallEN` + `fallen-mobile` | `SES-01`, `SES-02` | `VERIFY` | `fallen-mobile: feat/adp-01-adaptive-session` (03/12/2026) | Đã đồng bộ chủ đề trực tiếp từ `fallen-backend` (`getLearningTopics` qua `FirebaseRecommendationRepository`, `LocalLearningTopicsCache`, chuẩn hóa `travel`/`food`/`daily`/`camping`), triển khai `FirebaseRecommendationRepository` (`getLearningTopicRecommendations` với `useLearningProgress`, `effectiveCefrLevel`, `isChallenge`), hàng đợi đồng bộ ngoại tuyến `LocalTopicStudyOutbox` + `TopicStudySync` (`recordTopicStudy` qua `CommandReceipts`), lưu phản hồi `LocalAdaptiveFeedbackStore`, thích ứng mẫu/ngoại tuyến `SampleRecommendationRepository` (ôn lại từ chưa nhớ, đổi từ đã thuộc, điều chỉnh độ khó `A1`–`B1`), giữ nguyên lịch SRS hiện tại, tự làm mới & hiển thị lý do điều chỉnh trên `RecommendedSessionCard`. Đã qua `:app:assembleDebug`, `:app:lintDebug` (0 lỗi), 54/54 unit test (16 bộ) và 8/8 Android test trên `Pixel_6a(AVD) - 17` (`AdaptiveSessionJourneyTest` 1/1, `RecommendedSessionJourneyTest` 3/3, `InterestSelectionJourneyTest` 2/2, `LevelPlacementJourneyTest` 2/2). Còn chờ kiểm thử end-to-end với Firebase Emulator / `fallEN` staging và thử nghiệm `ADP-02` 7 ngày trước khi chốt `DONE`. |
| `ADP-02` | 5 · Thử mô hình xếp hạng từ phản hồi thật | `fallEN`, ML | `ADP-01` và đủ dữ liệu đánh giá | `TODO` | — | So sánh với phiên bản gợi ý ban đầu bằng kết quả ghi nhớ sau 7 ngày. |

## Tiêu chí nghiệm thu theo hạng mục

- **`ML-01`** Có tập dữ liệu Anh–Việt dùng được cho bản thử, kèm nguồn và phạm vi sử dụng. Ghi cách nối từ, từ loại, nghĩa và nhãn độ khó. CEFR-J có thể dùng làm nhãn ban đầu theo từ và từ loại. Với kho KALA khoảng 171.000 mục, ghi rõ quyền sử dụng trước khi đưa dữ liệu vào môi trường dùng chung. Seed 50 mục tự soạn đủ để kiểm tra luồng nối dữ liệu.
- **`ML-02`** Có lệnh chạy lại được và báo cáo khoảng 30 chủ đề, gồm chủ đề tự nhập ngoài danh mục Admin. Chấm 10 kết quả đầu theo **đúng chủ đề, đúng nghĩa, vừa trình độ** và so sánh với tìm từ khóa. Có ví dụ từ đa nghĩa và trường hợp kho từ thiếu ứng viên phù hợp.
- **`ONB-01`** Người học chọn nhiều thẻ chủ đề, bỏ qua hoặc chỉnh lại sở thích. Lựa chọn còn khi quay lại từ màn trình độ. Giao diện thẻ ảnh lấy cảm hứng từ Pinterest.
- **`LVL-01` và `LVL-02`** Bài xếp lớp khoảng 10–15 phút, có từ vựng trong ngữ cảnh, đọc hiểu và nghe hiểu. Ghi phiên bản câu hỏi và ngưỡng đã đối chiếu với đánh giá của người duyệt. Cả đường tự chọn và đường làm bài đều lưu mức khởi điểm. Đường làm bài trả thêm những phần cần ưu tiên.
- **`SES-01` và `SES-02`** Hai hồ sơ cùng nhập một chủ đề nhưng khác trình độ nhận danh sách từ có độ khó khác nhau. Bấm **Học ngay** mở đúng từ và đúng nghĩa đã gợi ý. Điều hướng vẫn dùng được khi backend chậm, và phiên đã lưu mở được khi mất mạng. Kiểm tra trên Firebase Emulator và Android với ít nhất một thẻ có ảnh minh họa và một thẻ văn bản.
- **`ADP-01` và `ADP-02`** Có ví dụ người học làm xong một buổi và nhận buổi sau thay đổi theo kết quả. Ghi nhận nội dung đã giao và kết quả làm bài, ôn lại để so sánh mô hình. Chỉ chuyển sang mô hình xếp hạng mới khi kết quả ghi nhớ sau 7 ngày tốt hơn trong thử nghiệm có nhóm đối chiếu.

**Có thể giao song song ngay:** `ML-01`, `ONB-01` và `LVL-01`. Trước khi tích hợp, người phụ trách `LVL-02`, `SES-01` và `SES-02` thống nhất hợp đồng dữ liệu để cùng dùng một bộ dữ liệu mẫu.
