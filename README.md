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

## Chạy app với Firebase Emulator

Trên Windows, khởi động Android emulator hoặc kết nối đúng một thiết bị đã bật
USB debugging. Đảm bảo repo backend `fallEN` nằm cạnh `fallen-mobile`, đã chạy
`npm ci` trong `fallEN`, và `node`, `npm`, `adb`, Java cùng Android SDK có trên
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

Trong app chọn **Kết nối Firebase Emulator** rồi đăng nhập bằng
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

## Gói từ điển local (tùy chọn)

Ứng dụng Android không đóng gói database KALA theo mặc định. Đặt file nguồn
`dictionary-full.sqlite` trong thư mục `kala-dictionary` cạnh `fallen-mobile`
(cấu trúc thư mục anh em), rồi tại thư mục `fallen-mobile` chuẩn bị asset:

```powershell
python .\tools\prepare-local-dictionary.py
```

Để build và cài app lên thiết bị/emulator đang kết nối mà không cần Firebase
Emulator, dùng:

```powershell
.\gradlew.bat :app:installDebug -PincludeLocalDictionary=true
```

Nếu asset đã được chuẩn bị trước đó, có thể bỏ qua lệnh Python. Mở app và chọn
chế độ **Dữ liệu mẫu** để tìm kiếm và mở mục từ local. Chọn **Lưu từ** trong
chi tiết hoặc popup, rồi mở **Kho từ → Trên thiết bị** để xem, xóa, học thẻ
và ôn SRS. Tra cứu thành công được ghi vào lịch sử của người dùng hiện tại.
Snapshot mục từ, kho và tiến độ học được giữ trên thiết bị qua các lần mở app.
Kho local không đồng bộ lên Firebase.

Từ mới lưu được hẹn ôn vào ngày hôm sau. SRS có năm cấp với khoảng cách
1, 3, 7, 14 và 30 ngày; **Đã nhớ** tăng một cấp, **Chưa nhớ** giảm một cấp,
giới hạn từ cấp 1 đến 5. Sau khi lật xem nghĩa, vuốt trái để chọn **Chưa nhớ**,
vuốt phải để chọn **Đã nhớ**, hoặc dùng hai nút đánh giá bên dưới thẻ.

Để dùng script emulator đã cấu hình sẵn, thêm switch này để không bỏ sót asset
khi script build và cài app:

```powershell
.\tools\start-firebase-emulator.ps1 -IncludeLocalDictionary
```

Script truyền `-PincludeLocalDictionary=true` cho Gradle. Build APK thủ công
mà không cài dùng `.\gradlew.bat :app:assembleDebug -PincludeLocalDictionary=true`.

Script kiểm tra schema và integrity của SQLite rồi chép nguyên trạng sang
`app/src/localDictionary/assets/dictionary/kala-9.5.2.sqlite`, đường dẫn đã
được Git ignore. Script không sửa database nguồn. Asset này khoảng 223 MiB
trước khi đóng APK. Chỉ build có `-PincludeLocalDictionary=true` mới thêm dữ
liệu vào gói ứng dụng; bỏ property này ở build thông thường. Reader mở bản
được đóng gói ở chế độ chỉ đọc và hỗ trợ tra chính xác hoặc theo tiền tố ở cả
hai chiều Anh→Việt và Việt→Anh. Chiều Việt→Anh cũng tra được bằng khóa không
dấu có sẵn trong `va.word_ko_dau`.

**Cảnh báo quyền phân phối:** ghi chú chuyển đổi hiện có nhận diện nguồn là
asset APK KALA 9.5.2 và đánh dấu license chưa xác minh. Chỉ dùng bản build
local để đánh giá. Không phân phối database hoặc APK có chứa database này cho
đến khi xác nhận được quyền tái phân phối và yêu cầu ghi nguồn.
