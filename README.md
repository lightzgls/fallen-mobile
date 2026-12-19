# fallEN Mobile

Ứng dụng Android dành cho Learner, repo riêng với backend và Content Admin.
Backend/admin web ở [lightzgls/fallen-backend](https://github.com/lightzgls/fallen-backend)
(tên cũ là `fallEN`). Máy chưa cài gì thì bắt đầu ở [Máy mới](#máy-mới).

Ứng dụng Compose có nhóm luồng từ điển, kho từ, bộ từ, flashcard và SRS.
Android namespace là `com.fallen`; application ID vẫn là `vn.fallen.mobile`
(debug thêm hậu tố `.debug`). Debug cho chọn dữ liệu mẫu hoặc kết nối Firebase
Emulator. Firebase Emulator dùng một Firebase app có tên riêng. Không cần
`google-services.json` để chạy hai môi trường debug này.

Không cần đăng nhập để học: tra cứu, lưu từ, chủ đề, flashcard, ôn tập, nối nghĩa, nghe
điền từ, Sinh tồn và thống kê đều chạy trên thiết bị, kể cả khi backend tắt. Nội dung học
đi kèm bản debug ([docs/offline.md](docs/offline.md)); dữ liệu học nằm trong SQLite, Room và
DataStore theo từng người dùng.

Khi đăng nhập, app chuyển toàn bộ dữ liệu của khách sang tài khoản: từ đã lưu, lịch ôn, chủ đề
đang học, lịch sử tra cứu, thống kê, kết quả Sinh tồn. Chủ đề và trình độ của khách chỉ được
dùng khi tài khoản chưa chọn. Sau đó app đồng bộ nền qua callable `syncLearnerData` trong repo
`fallEN`; không màn hình nào chờ bước này. Cách hoạt động ở
[docs/architecture.md](docs/architecture.md#sync).

Xem [luồng học và điểm ghép](docs/learning-flows.md). Để thử API thật, chạy
backend và seed theo README repo `fallEN`, mở app,
đăng nhập learner seed. Release cần Firebase resources và App Check đúng project.

## Máy mới

Làm theo thứ tự này để có backend, web admin và app Android chạy với đủ từ điển.

**1. Cài công cụ**

| Công cụ | Ghi chú |
| --- | --- |
| Git, Node.js 22 (kèm npm) | Đúng bản 22; setup dừng nếu gặp bản khác |
| Java 21 trở lên | JDK đi kèm Android Studio dùng được |
| Python 3.12 64-bit | Ubuntu cần thêm gói `python3.12-venv` |
| Android Studio hoặc Android SDK | Platform 37.0, Build Tools 36.0.0, Platform-Tools |

Không dùng Android Studio thì đặt `ANDROID_HOME` tới Android SDK.

**2. Clone hai repo cạnh nhau, nhánh `beta`**

`fallen-mobile` là repo riêng tư, nên tài khoản GitHub của bạn cần được cấp quyền trước.
Nhánh mặc định `main` chưa có các lệnh dưới đây.

```text
git clone --branch beta https://github.com/lightzgls/fallen-backend.git
git clone --branch beta https://github.com/lightzgls/fallen-mobile.git
```

**3. Bật một emulator Android hoặc cắm điện thoại đã bật USB debugging**, rồi chạy từ `fallen-backend`:

```powershell
# Windows
npm.cmd run setup:all -- -Mobile
```

```bash
# Ubuntu
npm run setup:all -- --mobile
```

Lệnh này cài dependencies, tải mô hình E5 và gói KALA v3, nạp từ điển vào Firebase Emulator,
tạo kho từ điển cho app, rồi build, cài và mở app. Lần đầu tải vài GB và mất nhiều phút.
Nếu có nhiều thiết bị, thêm `-Serial <id>` (Windows) hoặc `--serial <id>` (Ubuntu), lấy `<id>` từ `adb devices`.

**4. Kiểm tra.** App mở được, vào **Chủ đề** thấy 14 chủ đề và tra được một từ ngoài bộ mẫu, ví dụ `bridge`.
Web admin ở <http://127.0.0.1:5173>. Đăng nhập app bằng `learner@fallen.local` / `Local-demo-2026!`
(chỉ dành cho emulator). Giữ terminal mở khi cần đăng nhập và đồng bộ; nhấn Ctrl+C để dừng.

**Những lần sau**

| Muốn | Lệnh |
| --- | --- |
| Mở lại tất cả | Lệnh ở bước 3; các gói đã tải được dùng lại |
| Chỉ sửa app | Chạy app từ Android Studio. Kho từ điển đã nằm trong `.local/offline` |
| Chỉ backend và web admin | Lệnh ở bước 3, bỏ `-Mobile` / `--mobile` |
| Tạo lại kho từ điển | Dừng backend, rồi `node tools/build-offline.mjs` ([chi tiết](docs/offline.md)) |

**Lỗi hay gặp**

- *App chỉ có vài chục từ:* bản build thiếu kho từ điển; Gradle cũng in cảnh báo `No offline content`. Chạy lại bước 3.
- *Cổng đang được sử dụng:* một phiên Firebase khác còn mở. Dừng phiên đó rồi chạy lại.
- *Không có lệnh `setup:all`:* checkout đang ở `main`. Chạy `git switch beta` ở cả hai repo.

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
`app/build/outputs/apk/debug/app-debug.apk`. Chạy
`:app:connectedDebugAndroidTest` với emulator Android đang bật để kiểm tra dữ liệu và giao diện.
Chỉ `LearningBackendTest` và `SampleDataSmokeTest` cần backend emulator và seed.

## Từ điển KALA trên máy

Bản debug đóng sẵn một kho nội dung: khoảng 112 nghìn từ KALA với đồng nghĩa, trái nghĩa
và họ từ, cùng 14 chủ đề. `setup:all` với app Android tự tạo tệp này; tạo riêng bằng
`node tools/build-offline.mjs`. Build khi chưa có tệp thì app chỉ có 50 từ mẫu và Gradle in cảnh báo.
Chi tiết ở [docs/offline.md](docs/offline.md).
Lần mở đầu, app chép tệp vào bộ nhớ riêng (khoảng 168 MB) và kiểm tra SHA-256.
Tra cứu tiếng Anh, tiếng Việt và gợi ý khi gõ sai đều chạy trên máy, không gọi backend.
Nội dung đi theo bản cài app. Bản release không mang tệp này.

## Chạy app với Firebase Emulator

Bản debug vào thẳng ứng dụng. Dùng `-PshowEnvironmentPicker=true` khi cần hiện màn chọn dữ liệu mẫu dành cho phát triển.

### Nạp bộ 14 chủ đề KALA v3 bằng `setup:all`

Các bước nằm ở [Máy mới](#máy-mới). Trên Windows, có thể chạy
`powershell -NoProfile -ExecutionPolicy Bypass -File tools/setup-local.ps1` từ checkout Android thay cho
lệnh ở bước 3. Thêm `-SkipOffline` (Ubuntu: `--skip-offline`) để cài app mà không tạo lại kho từ điển.

Setup kiểm tra SHA-256 của gói KALA rồi nhập từ điển vào project `demo-fallen`. Chờ dòng
`KALA local topics ready (14 topics, full meaning index).` và thông báo server sẵn sàng.
App không cần phiên này để học: 14 chủ đề và từ điển đi kèm bản debug. Backend dùng cho đăng nhập,
đồng bộ, bộ từ đã xuất bản, báo lỗi nội dung và web admin.

### Dùng script Firebase Emulator riêng

Script này chỉ nạp 50 từ mẫu vào backend và không tạo kho từ điển cho app.

Trên Windows, khởi động Android emulator hoặc kết nối đúng một thiết bị đã bật
USB debugging. Đảm bảo repo `fallen-backend` nằm cạnh `fallen-mobile` và đã chạy
`npm ci` trong `fallen-backend`. Script Windows cũng nhận thư mục backend tên
`fallEN` từ các bản cài cũ. Cần có `node`, `npm`, `adb`, Java cùng Android SDK trên
PATH/cấu hình máy. Tại thư mục `fallen-mobile`, chạy:

```powershell
.\tools\start-firebase-emulator.ps1
```

Script dùng bản local của firebase-tools để build Functions và khởi động Auth,
Firestore, Storage cùng Functions emulator cho project `demo-fallen`; nếu đủ
bốn emulator đã chạy, script sẽ kết nối lại phiên đó. Sau khi các cổng sẵn sàng,
script seed dữ liệu demo và tự cấu hình `adb reverse` cho Auth
9099, Functions 5001 và Storage 9199; sau đó build, cài và mở app debug với
`-PfirebaseEmulatorHost=127.0.0.1`. Nếu có nhiều thiết bị, chỉ rõ serial từ
`adb devices`, ví dụ `-Serial emulator-5554`. Giữ cửa sổ PowerShell mở trong
khi dùng app. `Ctrl+C` dừng phiên do script khởi động; emulator có sẵn vẫn chạy.

Nếu backend đang chạy, dùng `.\tools\start-firebase-emulator.ps1 -ConnectOnly`
để nạp dữ liệu demo, cài và mở app. Lệnh kết thúc sau khi mở app và giữ các
cổng `adb reverse` đã thiết lập. Để khởi động cả backend, web admin và app trong
một lệnh, chạy `npm.cmd run start:local -- -Mobile` từ thư mục `fallen-backend`.

Mở app và đăng nhập bằng
`learner@fallen.local` / `Local-demo-2026!` (chỉ dành cho emulator). Seed lặp
an toàn và không ghi vào Firebase thật.

Để build thủ công cho thiết bị đã cấu hình `adb reverse`, dùng:

```powershell
adb reverse tcp:9099 tcp:9099
adb reverse tcp:5001 tcp:5001
adb reverse tcp:9199 tcp:9199
.\gradlew.bat :app:assembleDebug -PfirebaseEmulatorHost=127.0.0.1
```

Android Emulator tiêu chuẩn có thể giữ host mặc định `10.0.2.2`; thiết bị thật
cần `adb reverse` và host `127.0.0.1`.

Release cần Android Firebase resources cho project đã đăng ký và khai báo
`firebaseProjectId` trong Gradle properties. Bản build từ giá trị placeholder
hoặc project ID dạng `demo-*` sẽ dừng trước khi khởi tạo Firebase. App Check
Play Integrity được bật cho release.

## Sinh tồn từ vựng

Hành trình và Vô tận chạy trên máy bằng luật `endless.js` đóng gói từ backend; xem
[docs/offline.md](docs/offline.md). Để đo FPS của đòn phản công trên máy thật:

```powershell
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fallen.presentation.features.survival.SurvivalCounterBenchmark" "-Pandroid.testInstrumentationRunnerArguments.survivalBenchmark=true"
```

Bảng ghi nguồn và giấy phép ảnh nằm trong
[CREDITS.txt](app/src/main/assets/licenses/survival/CREDITS.txt)
và được đóng gói trong APK.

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
  hoặc chép Functions vào Android. Nội dung từ điển xuất từ release
  của server lúc build.

Xem [cấu trúc app](docs/architecture.md) và
[hợp đồng tích hợp backend](docs/backend-integration.md).

## Từ điển mẫu

Android có sẵn 50 mục từ Anh–Việt tự soạn. Chế độ **Dữ liệu mẫu** dùng trực tiếp
bộ từ này. Bản cài không có kho nội dung KALA cũng tra trong bộ từ mẫu.

Nguồn mẫu nằm tại `fallEN/tools/dictionary/sample-dictionary.json`. Firebase
Emulator nạp cùng nguồn khi chạy seed. Sau khi sửa nguồn mẫu, chạy
`node tools/dictionary/generate-android-sample.mjs` từ thư mục `fallEN` để
tạo lại dữ liệu Android. Thêm `--check` để kiểm tra hai bản khớp nhau.
