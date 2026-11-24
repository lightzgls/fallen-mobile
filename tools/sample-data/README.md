# Bộ dữ liệu mẫu fallEN

Chỉ chạy với Firebase Emulator project `demo-fallen`. KALA đầy đủ vẫn được đóng gói trong APK; bộ 200 từ tự soạn cung cấp dữ liệu ổn định để kiểm tra app.

## Nạp và chạy

Backend, Auth, Firestore và Storage emulator cần đang chạy. Android emulator dùng serial `emulator-5554` theo mặc định.

```powershell
.\tools\load-sample-data.ps1
```

Lệnh tạo nội dung và ảnh, seed backend, kiểm tra dữ liệu, build KALA, cài APK và mở tài khoản chính. Chạy lại giữ tiến độ của các tài khoản đã seed. Dùng `-Reset` để khôi phục các tài khoản mẫu; thao tác này chỉ xóa dữ liệu của sáu UID được liệt kê bên dưới, không reset toàn bộ emulator.

Đổi tài khoản trên APK đã cài:

```powershell
.\tools\load-sample-data.ps1 -DeviceOnly -SkipBuild -Profile returning
```

Mở bộ chọn tài khoản và kịch bản:

```powershell
& "$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" shell am start -n vn.fallen.mobile.debug/com.fallen.debug.SampleDataActivity
```

## Tài khoản

Mật khẩu local cho các tài khoản: `Local-demo-2026!`.

| Profile    | Email                   | UID               | Đã lưu | Đã nhớ | Đến hạn |
| ---------- | ----------------------- | ----------------- | -----: | -----: | ------: |
| active     | learner@fallen.local    | demo-learner      |     80 |    120 |      24 |
| new        | new@fallen.local        | sample-new        |      0 |      0 |       0 |
| done       | done@fallen.local       | sample-done       |     24 |     40 |       0 |
| returning  | returning@fallen.local  | sample-returning  |     50 |     80 |      40 |
| stress     | stress@fallen.local     | sample-stress     |    200 |    180 |      80 |
| disposable | disposable@fallen.local | sample-disposable |      5 |      5 |       0 |

`guest` đăng xuất và chuẩn bị bốn từ KALA trên thiết bị. Đăng nhập qua màn hình thật để kiểm tra việc nhận kho từ khách. Bộ chọn debug chuyển thẳng tài khoản và không thực hiện bước nhận từ khách này.

## Nội dung và phạm vi

- 200 từ có phiên âm; nội dung gồm nhiều nghĩa, nhiều loại từ, ví dụ/bản dịch, từ liên quan và alias. Phiên âm lấy từ KALA đóng gói, có bản bổ sung cho cụm từ và biến thể chính tả.
- Toàn bộ flashcard có ảnh chụp JPEG trên cả hai mặt; 10 bộ từ và 6 chủ đề AI cũng có ảnh chụp. Bộ ảnh nguồn được dùng chung theo chủ đề, không phải 200 ảnh chụp riêng biệt. Ví dụ breakfast dùng ảnh bàn ăn sáng, travel dùng ảnh nhà ga, study dùng ảnh thư viện.
- Ảnh từ Unsplash: [Martin Baron · bữa sáng](https://unsplash.com/photos/iFR8hUWJYYs), [Leslie Jones · hội thoại](https://unsplash.com/photos/OrGsX7eXsqE), [al fakhry · nhà ga](https://unsplash.com/photos/KwBYKzvPPTA), [Campaign Creators · công việc](https://unsplash.com/photos/gMsnXqILjp4), [Jamie Taylor · sách](https://unsplash.com/photos/-9C3TMXwQjQ), [Antje Winkler · thiên nhiên](https://unsplash.com/photos/8cH5aFnggnk), [Kevin Bhagat · máy tính](https://unsplash.com/photos/edMu3cQKrho), [Alexander Lunyov · đi dạo](https://unsplash.com/photos/KGv2NvNfLa8). [Giấy phép Unsplash](https://unsplash.com/license); danh sách nguồn được lưu trong photos/credits.json khi tải.
- Bộ ngắn, tên/mô tả dài, và tiến độ 0%, 10%, 25%, 40%, 60%, 90%, 100%. Bản mới có đủ 5 cấp SRS và lịch tương đối theo ngày chạy, múi giờ Việt Nam.
- Tài khoản active có avatar tùy chỉnh; tài khoản stress có tên dài và 25 tổng kết AI/25 báo lỗi để kiểm tra phân trang. Báo lỗi bao gồm đủ 5 nhóm và 5 trạng thái.
- Một năm hoạt động có ngày trống và các mức cường độ khác nhau. Số từ đã nhớ dựa trên wordProgress; số hoạt động cộng từ flashcard, SRS và game. Ôn lặp lại không tăng số từ đã nhớ.
- Local loader nạp lịch sử tra cứu, kho từ, lịch ôn, vị trí học và snapshot; đồng bộ backend không làm mất ảnh. Các entry KALA phong phú có thể mở từ lịch sử tra cứu để kiểm tra nhiều dạng từ, ghi chú và ví dụ.
- Bản release không chứa SampleDataActivity, phản hồi AI giả hay dữ liệu debug.

## Kịch bản lỗi và AI

Trong bộ chọn debug có các chế độ `live`, `ai-demo`, `slow`, `offline`, `retry`, `image-error`, `empty-decks`, `empty-topics`, `ai-limit`, `ai-error`, `pending`, `conflict`.

```powershell
.\tools\load-sample-data.ps1 -DeviceOnly -SkipBuild -Profile active -Scenario ai-demo
```

`ai-demo` chạy hội thoại với phản hồi cố định trên thiết bị, không gọi Gemini và không tạo lịch sử thật trên backend. Các lịch sử đã seed chỉ chứa tổng kết theo thiết kế backend, không có transcript có thể mở lại. `offline` mô phỏng lỗi callable, không tắt mạng Android; cần tắt Wi-Fi riêng nếu kiểm tra lỗi tải ảnh hoặc khả năng hoạt động khi thực sự mất mạng.

Các nguồn giới hạn và lỗi dữ liệu có thể bật độc lập:

```powershell
node tools/sample-data/scenario.mjs boundaries-on
node tools/sample-data/scenario.mjs quota-exhausted
node tools/sample-data/scenario.mjs unavailable-on
```

Khôi phục bằng `boundaries-off`, `quota-reset`, `unavailable-off`. Nguồn 0/1/4 từ kiểm tra bộ rỗng và ngưỡng nối nghĩa; tài khoản new dùng để kiểm tra AI cần bổ sung vốn từ. Các chế độ thay đổi dữ liệu nền phải tắt trước khi chạy kiểm tra số lượng chuẩn.

Kiểm tra thủ công trên thiết bị: Light/Dark/System, cỡ chữ lớn, giảm chuyển động, thiếu giọng UK/US, từ chối thông báo, widget từ 1×1 đến lớn, quyền mạng nội bộ Android 17. Dùng tài khoản disposable để thử đổi mật khẩu và xóa tài khoản; reset profile để tạo lại sau đó. Thao tác ghi có kết quả chưa xác định và thử lại bằng cùng command ID được kiểm tra trong FirebaseLearningStoreTest.

## Kiểm tra

```powershell
node tools/sample-data/verify.mjs
.\gradlew.bat :app:testDebugUnitTest --tests com.fallen.data.store.FirebaseLearningStoreTest -PkalaDatabase=.local/kala-full/kala-structured-v2.sqlite
& "$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" shell am instrument -w -r -e class com.fallen.app.SampleDataSmokeTest vn.fallen.mobile.debug.test/androidx.test.runner.AndroidJUnitRunner
```

Smoke test cần đã nạp profile active. Kiểm tra gồm số liệu backend và SQLite, đủ cấp SRS, ảnh tải được, hội thoại cố định qua nhiều lượt và lỗi tải lần đầu rồi thử lại. Báo cáo backend ghi tại `.local/sample-data/verification.json`.

Ảnh, manifest, device.json và accounts.json được sinh lại bởi công cụ. `device.json` được chép vào `app/src/debug/assets/sample-data/` trước khi build. Khi ngày thay đổi, chạy lại với `-Reset` để lịch đến hạn và hoạt động được dịch về ngày hiện tại.
