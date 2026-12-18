# Chạy ngoại tuyến trên Android

Bản debug có thể đóng gói dữ liệu KALA nội bộ và luật Sinh tồn (Hành trình và Vô tận) từ checkout backend bên cạnh. Giữ dữ liệu trong `.local/offline` vì bộ từ hiện tại chưa cho phép phân phối lại. Bản release không lấy tài sản từ thư mục này.

## Chuẩn bị

Dùng Python 3.12, Node 24 và bộ công cụ Android của dự án. Cài dependencies của backend, gồm esbuild ở thư mục gốc. Công cụ đọc thư mục `.local/kala-topics-v3` và các tệp `connections.review.json`, `related.review.json` của backend.

Một lệnh tạo đủ mọi thứ bản debug cần để chạy ngoại tuyến:

1. `.local/offline/published.sqlite`: bản xuất từ điển KALA của backend (`npm run kala:sqlite`). Chỉ tạo khi chưa có, mất vài phút. Muốn tạo lại khi bộ KALA thay đổi thì xoá tệp này trước.
2. `.local/offline/assets/content.sqlite` và `content.sha256`: kho nội dung của app, do `tools/offline/pack-content.py` tạo từ tệp trên. Tệp có 111.878 từ, từ liên quan (đồng nghĩa, trái nghĩa, họ từ), chỉ mục tiếng Anh và tiếng Việt, 14 chủ đề, 254.019 nghĩa theo chủ đề và trình độ, và các cặp đồng nghĩa cho Sinh tồn.
3. `.local/offline/assets/endless.js`: luật Sinh tồn của backend, kèm bước chạy thử Hành trình và Vô tận bằng Node.

```powershell
.\tools\build-offline.ps1
.\gradlew.bat assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`tools/setup-local.ps1` gọi lệnh này sau khi dựng backend; thêm `-SkipOffline` nếu không cần. Chạy lại khi bộ KALA hoặc luật Sinh tồn thay đổi. Lần mở đầu tiên, app chép kho nội dung vào vùng dữ liệu riêng và kiểm tra SHA-256, không cần mạng. Cài đè APK có nội dung mới sẽ thay bản cũ và dọn các tệp từ điển của phiên bản trước; nếu chép lỗi thì app giữ bản cũ. Bản cài không có kho nội dung chỉ có vài từ mẫu. App không tải từ điển từ backend.

## Kiểm tra

- Bật chế độ máy bay. Tra một từ tiếng Anh, một từ tiếng Việt và một từ gõ sai, bấm vào từ liên quan, mở chủ đề, học và đánh giá thẻ, đóng hẳn app rồi mở lại. Kiểm tra lịch ôn và kết nối lại để đồng bộ các lượt học chủ đề của tài khoản.
- Mở Sinh tồn từ vựng → Vô tận. Khi có mạng, chọn Chơi ngoại tuyến để vào Ván trên máy. Kiểm tra tiếp tục đúng câu sau khi mở lại và kỷ lục khi hết HP. Ván và kỷ lục lưu riêng theo người chơi trên thiết bị. Ván trực tuyến vẫn dùng Firebase.
- Khi chưa đăng nhập, mở Sinh tồn từ vựng → Hành trình. Ván chạy trên máy, lấy từ trong kho của khách và bù bằng từ KALA theo chủ đề khi kho có dưới 12 từ. Kiểm tra tiếp tục đúng trận sau khi mở lại và phần thưởng khi hạ Fire Worm lần đầu. Người đã đăng nhập vẫn chơi Hành trình trực tuyến theo tài khoản; ván Hành trình của khách không được chuyển sang tài khoản.
- Cài giọng Anh hoặc Mỹ của Android để có câu nghe ngoại tuyến. Khi thiếu giọng, game có thể thay câu nghe bằng câu chọn từ. Xếp hạng ngoại tuyến dùng dữ liệu chủ đề, lịch sử tra và phản hồi học trên máy. Dịch vụ E5 + FAISS vẫn ở phía máy chủ.
