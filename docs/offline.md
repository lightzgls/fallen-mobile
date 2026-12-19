# Chạy ngoại tuyến trên Android

Bản debug có thể đóng gói dữ liệu KALA nội bộ và luật Sinh tồn (Hành trình và Vô tận) từ checkout backend bên cạnh. Giữ dữ liệu trong `.local/offline` vì bộ từ hiện tại chưa cho phép phân phối lại. Bản release không lấy tài sản từ thư mục này.

## Chuẩn bị

`npm run setup:all -- -Mobile` (Ubuntu: `--mobile`) của backend làm hết phần này trước khi cài app; xem [Máy mới](../README.md#máy-mới). Phần dưới dành cho lúc cần tạo lại kho.

Cần Node 22 và một backend đã chạy xong `setup:all`: lệnh đó cài esbuild, tải gói KALA và tạo môi trường Python 3.12 có `numpy`. Công cụ tự tìm môi trường này; dùng `--python <đường-dẫn>` nếu nó ở nơi khác. Công cụ đọc thư mục `.local/kala-topics-v3` và các tệp `connections.review.json`, `related.review.json` của backend.

Một lệnh tạo đủ mọi thứ bản debug cần để chạy ngoại tuyến:

1. `.local/offline/published.sqlite`: bản xuất từ điển KALA của backend (`npm run kala:sqlite`). Chỉ tạo khi chưa có, mất vài phút. Bước này tự mở Firebase Emulator trên các cổng mặc định, nên hãy dừng backend trước. Khi `setup:all` đang chạy, thêm `--running` để xuất từ chính phiên đó. Muốn tạo lại khi bộ KALA thay đổi thì xoá tệp này trước.
2. `.local/offline/assets/content.sqlite` và `content.sha256`: kho nội dung của app, do `tools/offline/pack-content.py` tạo từ tệp trên. Tệp có 111.878 từ, từ liên quan (đồng nghĩa, trái nghĩa, họ từ), chỉ mục tiếng Anh và tiếng Việt, 14 chủ đề, 254.019 nghĩa theo chủ đề và trình độ, và các cặp đồng nghĩa cho Sinh tồn.
   Sau đó `tools/offline/rank-topics.py` xếp lại từ của từng chủ đề: mở đầu bằng bộ từ chọn tay trong `tools/offline/topic-core.txt`, tiếp theo là các từ gần bộ đó nhất theo vector E5 trong chỉ mục FAISS `meanings.faiss`; nhãn tự động không khớp thì không dùng để dạy. Bước này cũng tính sẵn bảng từ gần nghĩa mà widget dùng để gợi ý khi không có mạng. Sửa `topic-core.txt` rồi chạy riêng bước này là đủ, không cần tạo lại kho.
3. `.local/offline/assets/endless.js`: luật Sinh tồn của backend, kèm bước chạy thử Hành trình và Vô tận bằng Node.

```powershell
node tools/build-offline.mjs
.\gradlew.bat assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Trên Ubuntu dùng `./gradlew`. Chạy lại khi bộ KALA hoặc luật Sinh tồn thay đổi. Lần mở đầu tiên, app chép kho nội dung vào vùng dữ liệu riêng và kiểm tra SHA-256, không cần mạng. Cài đè APK có nội dung mới sẽ thay bản cũ và dọn các tệp từ điển của phiên bản trước; nếu chép lỗi thì app giữ bản cũ. Bản cài không có kho nội dung chỉ có vài từ mẫu. App không tải từ điển từ backend.

## Kiểm tra

- Bật chế độ máy bay. Tra một từ tiếng Anh, một từ tiếng Việt và một từ gõ sai, bấm vào từ liên quan, mở chủ đề, học và đánh giá thẻ, đóng hẳn app rồi mở lại. Kiểm tra lịch ôn và kết nối lại để đồng bộ các lượt học chủ đề của tài khoản.
- Tắt backend, mở Nối nghĩa và Nghe điền từ. Chơi với từ đã lưu, một chủ đề và một bộ từ đã tải; nguồn thiếu từ phải nói rõ lý do.
- Mở Sinh tồn từ vựng, chơi Hành trình và Vô tận, lúc chưa đăng nhập và lúc đã đăng nhập. Cả hai chạy trên máy với cùng luật: lấy từ đã lưu trước, bù bằng từ theo chủ đề và trình độ. Kiểm tra tiếp tục đúng câu sau khi mở lại, kỷ lục Vô tận khi hết HP và phần thưởng khi hạ Fire Worm lần đầu. Ván và kỷ lục lưu riêng theo người chơi.
- Cài giọng Anh hoặc Mỹ của Android để có câu nghe ngoại tuyến. Khi thiếu giọng, game có thể thay câu nghe bằng câu chọn từ. Xếp hạng ngoại tuyến dùng dữ liệu chủ đề, lịch sử tra và phản hồi học trên máy. Dịch vụ E5 + FAISS vẫn ở phía máy chủ; app chỉ mang theo kết quả tính sẵn từ các vector đó.
- Widget: tra vài từ, đợi qua chu kỳ đổi từ; widget lần lượt hiện từ đã lưu và từ có nhãn “Gợi ý cho bạn”. Bấm vào phải mở đúng từ.
