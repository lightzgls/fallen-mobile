# fallEN Mobile

Ứng dụng Android dành cho Learner, repo riêng với backend và Content Admin.
Backend/admin web ở [lightzgls/fallEN](https://github.com/lightzgls/fallEN).

Ứng dụng Compose có nhóm luồng từ điển, kho từ, bộ từ, flashcard và SRS.
Android namespace là `com.fallen`; application ID vẫn là `vn.fallen.mobile`
(debug thêm hậu tố `.debug`). Debug cho chọn dữ liệu mẫu hoặc kết nối Firebase
Emulator. Firebase Emulator dùng một Firebase app có tên riêng. Không cần
`google-services.json` để chạy hai môi trường debug này.

Người chưa đăng nhập dùng được tra cứu, lưu từ, bộ từ, flashcard, SRS, nối nghĩa
và nghe điền từ. Bản debug có gói ngoại tuyến cho khách chơi cả Hành trình lẫn Vô tận
của Sinh tồn từ vựng trên máy ([tools/OFFLINE.md](tools/OFFLINE.md)). Dữ liệu học được giữ trong SQLite trên thiết bị; Home có lời mời
đăng nhập, còn hội thoại AI yêu cầu tài khoản. Khi đăng nhập, app chuyển kho từ,
lịch ôn và vị trí học local sang tài khoản. Từ thuộc từ điển đã xuất bản và vị trí
bộ từ được đưa vào hàng đợi đồng bộ; mất mạng sẽ thử lại với cùng mã lệnh.
Mục KALA chưa xuất bản và kết quả trò chơi của khách vẫn chỉ có trên thiết bị.

Backend cần các callable `getPublicDeckSource`, `getPublicImageAsset` và
`importGuestProgress` trong repo `fallEN`. Kiểm tra trên emulator bằng
`node tools/check-guest-mode.mjs` và các Android test `GuestLearningTest`,
`GuestUiJourneyTest`. Script tạo tài khoản kiểm thử riêng rồi tự dọn dữ liệu đó.

Xem [luồng học và điểm ghép](docs/learning-flows.md). Để thử API thật, chạy
backend và seed theo README repo `fallEN`, mở app,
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

## Tra cứu KALA trong bản debug nội bộ

### Xem thử dữ liệu đã chuyển đổi trong app

Toàn bộ database KALA (cả Anh–Việt và Việt–Anh), không giới hạn từ:

```powershell
python tools/format-kala-database.py --input ../kala-dictionary/dictionary-full.sqlite --output .local/kala-full/kala-structured-v2.sqlite
.\gradlew.bat :app:assembleDebug -PdictionaryPreviewDatabase=.local/kala-full/kala-structured-v2.sqlite
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n vn.fallen.mobile.dictionarypreview/com.fallen.app.MainActivity
```

Công cụ dùng parser chung tại `../fallEN/tools/dictionary/kala/lexical.py`
(có thể đổi bằng `--parser`). Database đích lưu nghĩa, tất cả ví dụ và bản dịch,
quan hệ từ, nghĩa Anh–Anh, biến thể từ, ghi chú cách dùng và bản gốc để đối chiếu. Alias được
giải về mục từ chính; redirect lỗi vẫn được giữ, không bỏ dòng. Hai chiều tra
cứu tách riêng và có chỉ mục, app đọc từng mục theo nhu cầu. Báo cáo
`kala-structured-v2.report.json` ghi số lượng nguồn/đích và checksum nguồn.
Chọn đường dẫn đích mới khi chuyển lại; công cụ không ghi đè database có sẵn.

Định dạng v2 đặt chú giải tiếng Anh cạnh nghĩa tương ứng, tách nghĩa Anh–Anh
thành từng nghĩa và ví dụ, tách biến thể thành các dòng loại/từ/phiên âm.
Không nối nội dung vào khối “Thông tin bổ sung”. Có thể nâng database v1 hiện
có bằng `python tools/structure-kala-database.py --input <v1.sqlite> --output <v2.sqlite>`.

App toàn bộ database có tên **fallEN KALA** (cập nhật app preview đã cài),
không cần đăng nhập. Thử `electricity`, `photosynthesis`, `computer`, `chạy`
hoặc bất kỳ mục từ nào trong KALA; lưu từ và học flashcard trên thiết bị.

Để xem manifest đã chuyển sang định dạng fallEN, truyền đường dẫn JSON khi build:

```powershell
python tools/prepare-dictionary-preview.py --manifest .local/dictionary-format-review/manifest.review.json --input ../kala-dictionary/dictionary-full.sqlite --output .local/dictionary-format-review/manifest.preview.json
.\gradlew.bat :app:assembleDebug -PdictionaryPreviewManifest=.local/dictionary-format-review/manifest.preview.json
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n vn.fallen.mobile.dictionarypreview/com.fallen.app.MainActivity
```

Bản này có tên **fallEN Dictionary Preview**, cài riêng với app debug bình thường
và mở dữ liệu local ngay, không cần đăng nhập. Tìm `apple`, `bank`, `book`,
`complete`, `run` để kiểm tra nghĩa và ví dụ đã chuyển đổi; các từ mẫu khác vẫn
có sẵn để thử bộ học. Có thể lưu từ vào Kho từ rồi chọn học bằng flashcard.
Thay JSON và build lại để xem lần chuyển đổi tiếp theo. Bản release không chứa
manifest xem thử. Đây là bản xem kết quả chuyển đổi hiện tại, chưa phải dữ liệu
đã được biên tập hoặc nhóm lại theo mức độ phổ biến.

`prepare-dictionary-preview.py` bổ sung trường `related` từ các phần quan hệ
trong SQLite nguồn: đồng nghĩa, trái nghĩa, họ từ và cụm từ được ghi rõ.
Thành ngữ/cụm từ đã có trong nghĩa cũng được giữ trong tab Cụm từ; không suy
diễn quan hệ từ ví dụ hoặc từ lớp HTML `collocate` vốn còn chứa bảng chia từ.
Nếu nguồn không có quan hệ tương ứng, tab hiển thị thông báo thiếu dữ liệu.
Manifest gốc và SQLite được giữ nguyên; file `.preview.json` dùng để xem thử
trong app, không phải manifest để xuất bản qua backend.

Chạy từ thư mục `fallen-mobile`:

```powershell
$assets = 'app/src/localDictionary/assets/dictionary'
New-Item -ItemType Directory -Force $assets | Out-Null
Copy-Item ../kala-dictionary/dictionary-full.sqlite "$assets/kala-9.5.2.sqlite"
.\gradlew.bat :app:assembleDebug -PwithKalaDictionary=true
```

Tra cứu chính và tra nhanh ưu tiên dữ liệu trên máy, gồm bản phát hành đã tải
và KALA Anh–Việt hoặc Việt–Anh. Chế độ Firebase chỉ tra trên backend khi cả hai
nguồn trên máy không có kết quả. Lần tra KALA đầu tiên chép SQLite vào bộ nhớ riêng
của app (khoảng 222 MiB). Tệp SQLite được Git bỏ qua. KALA chỉ có trong bản
debug được bật cờ này và dùng để đánh giá nội bộ vì quyền phân phối chưa xác minh.

## Chạy app với Firebase Emulator

Bản debug vào thẳng ứng dụng. Dùng `-PshowEnvironmentPicker=true` khi cần hiện màn chọn dữ liệu mẫu dành cho phát triển.

### Nạp bộ 14 chủ đề KALA v3 bằng `setup:all`

Clone hai repo cạnh nhau từ cùng một thư mục.

```text
git clone --branch beta https://github.com/lightzgls/fallen-backend.git
git clone --branch beta https://github.com/lightzgls/fallen-mobile.git
```

Cần Node.js 22, npm, Java 21 trở lên, Python 3.12 64-bit và Android SDK
Platform 37. Bật Android Emulator hoặc kết nối thiết bị đã bật USB debugging.
Dừng phiên Firebase local đang dùng các cổng mặc định trước khi chạy setup.

Từ thư mục `fallen-backend` trên Windows, chạy lệnh sau.

```powershell
npm.cmd run setup:all -- -Mobile
```

Trên Ubuntu, chạy từ cùng thư mục:

```bash
npm run setup:all -- --mobile
```

Dùng `npm.cmd run setup:all` hoặc `npm run setup:all` nếu chỉ cần backend và web admin.
Trên Windows, có thể chạy `powershell -NoProfile -ExecutionPolicy Bypass -File tools/setup-local.ps1`
từ checkout Android để mở cả app. Nếu có nhiều thiết bị, lấy serial bằng `adb devices`
rồi truyền `-Serial emulator-5554` trên Windows hoặc `--serial emulator-5554` trên Ubuntu.

Lần đầu, setup tải mô hình E5 và gói KALA v3 chứa nhãn chủ đề cùng chỉ mục FAISS, kiểm tra SHA-256 rồi nhập từ điển vào
Firebase Emulator (`demo-fallen`). Giữ terminal mở. Chờ dòng
`KALA local topics ready (14 topics, full meaning index).` và thông báo server sẵn sàng.
Trong app, tab **Chủ đề** sẽ hiện **14 chủ đề**. Nếu tab đang mở từ trước, chuyển
sang tab khác rồi mở lại **Chủ đề** để tải danh mục mới.

Một phiên Firebase mới chạy `start:local` và seed mặc định có 4 chủ đề mẫu.
Chạy `setup:all` khi cần nạp lại danh mục KALA vào một phiên Firebase mới.
Nhấn Ctrl+C trong terminal chạy setup để dừng phiên local.

### Dùng script Firebase Emulator riêng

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

## Thử Vocabulary Survival V4 trên staging

Bản debug kết nối Firebase Emulator đã có lối vào **Hôm nay → Nối nghĩa → Sinh tồn từ vựng V4**.
Để chạy bộ kiểm thử Android với Firebase Emulator từ checkout backend `fallEN`, mở Android Emulator rồi chạy `npm run test:survival-v4 -- --android ../fallen-mobile emulator-5554`. Thay đường dẫn và serial theo hai checkout và emulator đang dùng.
Để đo FPS của đòn phản công, dùng `npm run test:survival-v4 -- --counter ../fallen-mobile SERIAL` từ cùng checkout backend và chọn máy đã mở khóa.
Lệnh cài gói riêng **fallEN Survival Benchmark** (`vn.fallen.mobile.survivalbench`) bên cạnh bản fallEN đang có.

Để tạo bản staging, cấu hình Firebase và App Check cho project staging,
đặt `SURVIVAL_V4_ENABLED=true` trong cấu hình Functions của project đó
và build APK Android cùng project.

```powershell
.\gradlew.bat :app:assembleRelease -PenableSurvivalV4=true -PfirebaseProjectId=staging-project-id
```

Cờ Android thêm lối vào V4 và bộ hình chiến đấu vào APK. Cờ Functions mở
các Callable V4 sau bước xác thực và App Check. Cả hai cờ mặc định tắt
ngoài Firebase Emulator.

Để kiểm tra nội dung APK release sau khi đóng gói, chạy hai lệnh sau.

```powershell
.\gradlew.bat :app:verifySurvivalV4ReleaseAssets -PenableSurvivalV4=false
.\gradlew.bat :app:verifySurvivalV4ReleaseAssets -PenableSurvivalV4=true
```

Bảng ghi nguồn và giấy phép ảnh của V4 nằm trong
[CREDITS.txt](app/src/survivalV4/assets/licenses/survival-v4/CREDITS.txt)
và được đóng gói trong APK có bật V4.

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
  qua release.

Xem [cấu trúc app](docs/architecture.md) và
[hợp đồng tích hợp backend](docs/backend-integration.md).

## Từ điển mẫu

Android có sẵn 50 mục từ Anh–Việt tự soạn. Chế độ **Dữ liệu mẫu** dùng trực tiếp
bộ từ này. Khi dùng Firebase, app dùng bản đã tải xuống và có sẵn bộ từ mẫu
để tra và lưu ngay cả khi chưa kết nối lần đầu.

Nguồn mẫu nằm tại `fallEN/tools/dictionary/sample-dictionary.json`. Firebase
Emulator nạp cùng nguồn khi chạy seed. Sau khi sửa nguồn mẫu, chạy
`node tools/dictionary/generate-android-sample.mjs` từ thư mục `fallEN` để
tạo lại dữ liệu Android. Thêm `--check` để kiểm tra hai bản khớp nhau.

**Kho từ** mở, lưu, xóa và ôn được khi mất mạng. Khi đăng nhập và có kết nối,
app gửi thay đổi của kho lên tài khoản và cập nhật phần từ điển đã xuất bản.
Tiến độ ôn trong kho được lưu trên máy.
