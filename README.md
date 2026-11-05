# fallEN Mobile

Ứng dụng Android dành cho Learner, repo riêng với backend và Content Admin.
Backend/admin web ở [lightzgls/fallEN](https://github.com/lightzgls/fallEN).

Ứng dụng Compose có nhóm luồng từ điển, kho từ, bộ từ, flashcard và SRS.
Android namespace là `com.fallen`; application ID vẫn là `vn.fallen.mobile`
(debug thêm hậu tố `.debug`). Debug cho chọn dữ liệu mẫu hoặc kết nối Firebase
Emulator. Firebase Emulator dùng một Firebase app có tên riêng. Không cần
`google-services.json` để chạy hai môi trường debug này. Game, AI và app shell
tài khoản đầy đủ thuộc các nhóm triển khai tiếp theo.

Xem [luồng học và điểm ghép](docs/learning-flows.md). Để thử API thật, chạy
backend và seed theo README repo `fallEN`, chọn **Kết nối Firebase Emulator**,
đăng nhập learner seed. Release cần Firebase resources và App Check đúng project.

## Mở bằng Android Studio

1. Chọn **File → Open**, mở thư mục gốc `fallen-mobile` chứa
   `settings.gradle.kts`, rồi chờ Gradle Sync.
2. Trong **Settings → Build, Execution, Deployment → Build Tools → Gradle**,
   chọn JDK 21 (hoặc JDK 25 nếu máy đã cấu hình Gradle dùng bản đó); dùng
   **Gradle Wrapper**.
3. Cài **Android SDK Platform 37.0** và **Build Tools 36.0.0** bằng SDK Manager
   nếu máy chưa có. Android Studio tự tạo `local.properties` cho SDK trên máy.
4. Chọn cấu hình **app**, chọn emulator/điện thoại Android 8.0 trở lên và Run.

Không mở riêng thư mục `app/`. Không cần mở repo backend để Gradle Sync.

## Build bằng terminal

Trên Windows, đặt `JAVA_HOME` tới JDK 21 (hoặc JDK 25 theo cấu hình máy) và
`ANDROID_HOME` tới Android SDK,
hoặc để Android Studio tạo `local.properties`, rồi chạy:

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

Trên macOS/Linux dùng `./gradlew`. Debug APK nằm ở
`app/build/outputs/apk/debug/app-debug.apk`. Có kiểm thử thiết bị cho
tra cứu/lưu, ôn SRS và Room.
Chạy `:app:connectedDebugAndroidTest` với emulator Android đang bật. Test Room
không cần Firebase; `LearningBackendTest` yêu cầu backend emulator và seed.
Nếu dùng `adb reverse`, chạy `adb reverse tcp:9099 tcp:9099` và
`adb reverse tcp:5001 tcp:5001`, rồi thêm
`-PfirebaseEmulatorHost=127.0.0.1` vào lệnh Gradle.

Release cần Android Firebase resources cho project đã đăng ký và khai báo
`firebaseProjectId` trong Gradle properties. Bản build từ giá trị placeholder
hoặc project ID dạng `demo-*` sẽ dừng trước khi khởi tạo Firebase. App Check
Play Integrity được bật cho release.

## Nền tảng

Kotlin + Jetpack Compose/Material 3, Gradle Kotlin DSL; minSdk 26,
compile/targetSdk 37. Dependency trực tiếp được chốt trong
`gradle/libs.versions.toml`, dependency đã resolve được khóa trong
`app/gradle.lockfile`. Khi thay phiên bản, chạy lại lệnh build với
`--write-locks` và review diff lockfile.

AGP 9.2 có Kotlin tích hợp sẵn, nên project chỉ áp dụng Compose compiler
plugin và không thêm `org.jetbrains.kotlin.android` lần nữa.

## Ranh giới repo

- Repo này: UI Android, ViewModel, Repository/Store client, TTS, Room,
  widget và nhắc học trên thiết bị khi triển khai các feature tương ứng.
- Repo `fallEN`: Firebase Functions/Auth/Firestore/Storage/Rules, nghiệp vụ
  phía server, pipeline dữ liệu từ điển và admin web React.
- Mobile tích hợp qua Firebase SDK/Callable; không import source TypeScript
  hoặc chép Functions vào Android. Nội dung từ điển được server công bố
  qua release; database KALA và script chuyển đổi ở phía backend.

Xem [cấu trúc app](docs/architecture.md) và
[hợp đồng tích hợp backend](docs/backend-integration.md).
