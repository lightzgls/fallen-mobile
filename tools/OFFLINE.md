# Chạy ngoại tuyến trên Android

Bản debug có thể đóng gói dữ liệu KALA nội bộ và luật Sinh tồn (Hành trình và Vô tận) từ checkout backend bên cạnh. Giữ dữ liệu trong `.local/offline` vì bộ từ hiện tại chưa cho phép phân phối lại. Bản release không lấy tài sản từ thư mục này.

## Chuẩn bị

Dùng Python 3.12, Node 24 và bộ công cụ Android của dự án. Cài dependencies của backend, gồm esbuild ở thư mục gốc. Bản đã kiểm tra dùng backend `7d3baae`, thư mục `.local/kala-topics-v3`, tệp `connections.review.json` và bản xuất Storage của Firebase Emulator chứa manifest phát hành.

### Từ điển KALA đóng sẵn trong APK

Bản debug mang sẵn SQLite từ điển đã xử lý xong. Lần mở đầu tiên, app chép tệp này vào `databases/fallen-published-dictionary.db` và kiểm tra SHA-256, nên tra cứu dùng được ngay mà không phải tải khoảng 112 nghìn từ qua Functions. Sau đó app chỉ tải phần thay đổi khi backend có release mới. Nếu release đóng sẵn không còn trên backend, app vẫn dùng dữ liệu đóng sẵn trong lúc tải bản đầy đủ của release đang hoạt động.

Tạo tệp từ thư mục `fallEN`. Lệnh mở emulator tạm, seed KALA, ghi SQLite theo đúng định dạng của app rồi tắt emulator. Không cần thiết bị Android:

```powershell
npm.cmd run kala:sqlite -- ../fallen-mobile/.local/offline/assets/dictionary/published.sqlite
```

Kết quả là `published.sqlite` và `published.sha256` trong `.local/offline/assets/dictionary`. Bản debug tự đóng gói hai tệp này. Chạy lại lệnh khi bộ KALA thay đổi, vì mã release phụ thuộc vào nội dung bộ dữ liệu. Cài đè APK có tệp mới sẽ thay từ điển trên máy bằng bản mới.

### Gói ngoại tuyến cho chủ đề và Sinh tồn

Gói này dùng `published.sqlite` ở trên làm nguồn, không cần xuất từ thiết bị:

```powershell
Copy-Item .local/offline/assets/dictionary/published.sqlite .local/offline/source.db
```

Công cụ kiểm tra các cặp mã từ và phiên bản với manifest trước khi đóng gói. Nếu dữ liệu đang cập nhật hoặc phiên bản lệch, đồng bộ xong rồi xuất lại. Từ thư mục gốc Android, điều chỉnh đường dẫn backend và Storage theo máy:

```powershell
python tools/pack-offline.py .local/offline/source.db ../beta-backend ../../local-data/demo-fallen/current/storage_export/blobs
node tools/build-endless.cjs ../beta-backend
node tools/test-endless.cjs
node tools/test-survival-local.cjs
.\gradlew.bat -PenableSurvivalV4=true assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Chạy lại lệnh đóng gói khi đổi dữ liệu và dựng lại endless.js khi đổi luật. Máy chơi đã cài APK có đủ tài sản có thể giải nén và kiểm tra SHA-256 lần đầu mà không cần kết nối. Nếu thiếu tài sản, app vẫn dùng luồng trực tuyến hiện có.

## Kiểm tra

- Bật chế độ máy bay. Tra một từ mới, mở chủ đề, học và đánh giá thẻ, đóng hẳn app rồi mở lại. Kiểm tra lịch ôn và kết nối lại để đồng bộ các lượt học chủ đề của tài khoản.
- Mở Sinh tồn từ vựng → Vô tận. Khi có mạng, chọn Chơi ngoại tuyến để vào Ván trên máy. Kiểm tra tiếp tục đúng câu sau khi mở lại và kỷ lục khi hết HP. Ván và kỷ lục lưu riêng theo người chơi trên thiết bị. Ván trực tuyến vẫn dùng Firebase.
- Khi chưa đăng nhập, mở Sinh tồn từ vựng → Hành trình. Ván chạy trên máy, lấy từ trong kho của khách và bù bằng từ KALA theo chủ đề khi kho có dưới 12 từ. Kiểm tra tiếp tục đúng trận sau khi mở lại và phần thưởng khi hạ Fire Worm lần đầu. Người đã đăng nhập vẫn chơi Hành trình trực tuyến theo tài khoản; ván Hành trình của khách không được chuyển sang tài khoản.
- Cài giọng Anh hoặc Mỹ của Android để có câu nghe ngoại tuyến. Khi thiếu giọng, game có thể thay câu nghe bằng câu chọn từ. Xếp hạng ngoại tuyến dùng dữ liệu chủ đề, lịch sử tra và phản hồi học trên máy. Dịch vụ E5 + FAISS vẫn ở phía máy chủ.
