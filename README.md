# fallEN Mobile

Ứng dụng Android dành cho Learner, repo riêng với backend và Content Admin.
Backend/admin web ở [lightzgls/fallEN](https://github.com/lightzgls/fallEN).

Đây là khung Android Studio có app Compose chạy được và Preview cho màn
khởi đầu. Các chức năng từ điển, đăng nhập, học/SRS, game và AI chưa được
triển khai. App chưa kết nối Firebase, vì vậy không cần `google-services.json`
để mở, sync hoặc chạy khung này.

## Mở bằng Android Studio

1. Chọn **File → Open**, mở thư mục gốc `fallen-mobile` chứa
   `settings.gradle.kts`, rồi chờ Gradle Sync.
2. Trong **Settings → Build, Execution, Deployment → Build Tools → Gradle**,
   chọn Gradle JDK 21 hoặc JDK tương thích AGP; dùng **Gradle Wrapper**.
3. Cài **Android SDK Platform 37.0** và **Build Tools 36.0.0** bằng SDK Manager
   nếu máy chưa có. Android Studio tự tạo `local.properties` cho SDK trên máy.
4. Chọn cấu hình **app**, chọn emulator/điện thoại Android 8.0 trở lên và Run.

Không mở riêng thư mục `app/`. Không cần mở repo backend để Gradle Sync.

## Build bằng terminal

Trên Windows, đặt `JAVA_HOME` tới JDK 21 và `ANDROID_HOME` tới Android SDK,
hoặc để Android Studio tạo `local.properties`, rồi chạy:

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

Trên macOS/Linux dùng `./gradlew`. Debug APK nằm ở
`app/build/outputs/apk/debug/app-debug.apk`. Hiện chưa có test nghiệp vụ;
task unit test được giữ trong lệnh kiểm tra để dùng khi phát triển feature.

## Nền tảng

Kotlin + Jetpack Compose/Material 3, Gradle Kotlin DSL; minSdk 26,
compile/targetSdk 37. Dependency trực tiếp được chốt trong
`gradle/libs.versions.toml`, dependency đã resolve được khóa trong
`app/gradle.lockfile`. Khi thay phiên bản, chạy lại lệnh build với
`--write-locks` và review diff lockfile.

AGP 9.2 có Kotlin tích hợp sẵn, nên project chỉ áp dụng Compose compiler
plugin và không thêm `org.jetbrains.kotlin.android` lần nữa.

## Ranh giới repo

- Repo này: UI Android, ViewModel, Repository/Store client, TTS, Room/DataStore,
  widget và nhắc học trên thiết bị khi triển khai các feature tương ứng.
- Repo `fallEN`: Firebase Functions/Auth/Firestore/Storage/Rules, nghiệp vụ
  phía server, pipeline dữ liệu từ điển và admin web React.
- Mobile tích hợp qua Firebase SDK/Callable; không import source TypeScript
  hoặc chép Functions vào Android. Nội dung từ điển được server công bố
  qua release; database KALA và script chuyển đổi ở phía backend.

Xem [cấu trúc app](docs/architecture.md) và
[hợp đồng tích hợp backend](docs/backend-integration.md).
