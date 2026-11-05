# Cấu trúc Android

```text
app/src/main/java/vn/fallen/mobile/
  MainActivity.kt
  feature/home/HomeScreen.kt
  ui/theme/Theme.kt
```

Khung dùng một module `:app` để có thể mở và chạy ngay trong Android Studio.
Khi triển khai từng feature, đặt màn/UiState/ViewModel trong `feature/<name>`,
model và hợp đồng Repository/Store ở `core/`, adapter Firebase/local/TTS ở
`data/`. Chỉ tách Gradle modules khi có ranh giới phụ thuộc thực tế.

UI Compose thu StateFlow bằng lifecycle API; ViewModel điều phối sự kiện;
Repository/Store truy cập Firebase hoặc dữ liệu thiết bị. Kết quả học, SRS,
điểm game, quota và quyền truy cập do backend xác nhận. Mobile không tạo
một bản thuật toán server riêng.

Room/DataStore sẽ dành cho cache và tùy chọn đúng UID. Transcript AI và
mật khẩu không được lưu vào SavedStateHandle, database, log hoặc backup.
App khung hiện tắt backup; chính sách cho dữ liệu local cụ thể sẽ được bổ
sung cùng feature. Không có dữ liệu cá nhân hoặc credential trong khung.

Các màn nghiệp vụ và giao diện từ Figma chưa nằm trong commit khởi tạo.
Thiết kế nguồn hiện có ở repo/workspace thiết kế riêng; không đưa các file
ảnh xuất hoặc SQLite lớn vào Git của mobile chỉ để làm tham chiếu.

Nguồn build:

- [AGP 9.2 và Gradle/JDK tương thích](https://developer.android.com/build/releases/agp-9-2-0-release-notes)
- [Kotlin tích hợp trong AGP](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Compose BOM](https://developer.android.com/develop/ui/compose/bom)
