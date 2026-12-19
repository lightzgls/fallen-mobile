# Tích hợp với backend fallEN

Backend lưu dữ liệu; app tự tra cứu, chọn từ, chấm và thống kê trên máy. App chỉ gọi backend cho các việc
dưới đây, và không màn hình học nào chờ kết quả. Hợp đồng request nằm ở `functions/src/contracts/` và
`functions/src/routes/` của repo [fallEN](https://github.com/lightzgls/fallEN).

## Callable app đang dùng

| Việc | Callable | Nơi gọi |
| --- | --- | --- |
| Đồng bộ dữ liệu học | `syncLearnerData` | `data/sync/LearnerDataSync` |
| Đọc một lần dữ liệu tài khoản cũ | `syncVocabulary`, `getTopicCollection`, `getLearningDays` | `data/sync/AccountImport` |
| Bộ từ đã xuất bản và ảnh | `getPublishedDecks`, `getPublicDeckSource`, `getPublicImageAsset` | `data/remote/FirebaseDeckDownloads`, `PublicImages` |
| Hồ sơ, ảnh đại diện | `ensureProfile`, `getProfile`, `saveProfile`, `beginAvatarUpload`, `finalizeAvatar` | `data/remote` |
| Báo lỗi nội dung | `getReportContext`, `submitReport`, `getMyReports`, `getMyReport` | `data/remote/FirebaseReportRepository` |
| Xoá tài khoản | `getDeletionInfo`, `requestDeletion`, `getDeletionStatus` | `data/remote/FirebaseAccountDeletionRepository` |
| Đối chiếu lệnh ghi | `getCommandStatus` | `CommandReceipts` |

Các callable học tập khác của backend vẫn còn nhưng app không gọi nữa. Cách đồng bộ và quy tắc gộp ở
[architecture.md](architecture.md#sync).

## Quy tắc khi gọi

- Firebase SDK xử lý đăng nhập; backend nhận UID từ token và kiểm tra App Check, trạng thái tài khoản và quyền sở
  hữu. `syncLearnerData` nhận thêm `owner` chỉ để từ chối khi app vừa đổi tài khoản.
- Lệnh ghi có `commandId` giữ nguyên mã và nội dung khi thử lại. Mất phản hồi thì hỏi `getCommandStatus` trước khi
  gửi lại.
- Lỗi nghiệp vụ nằm trong `FirebaseFunctionsException.details.code`, ví dụ `PROFILE_PENDING`, `ACCOUNT_DELETING`,
  `VALIDATION_FAILED`. Không dùng nội dung message để phân nhánh.
- Không đưa service-account JSON hoặc credential IAM vào app.
- Đổi hợp đồng thì cập nhật cả hai repo trong cùng đợt.

## Môi trường local

Project `demo-fallen`, region `asia-southeast1`. Android Emulator gọi máy phát triển qua `10.0.2.2`; thiết bị thật
dùng `adb reverse` và `-PfirebaseEmulatorHost=127.0.0.1`.

| Dịch vụ | Cổng máy phát triển |
| --- | ---: |
| Firebase Auth emulator | 9099 |
| Functions emulator | 5001 |
| Firestore emulator | 8080 |
| Storage emulator | 9199 |

Debug khởi tạo một Firebase app có tên riêng, nên không dùng nhầm app mặc định của bản phát hành. Bản phát hành kiểm
tra project ID với thuộc tính Gradle `firebaseProjectId` và dừng nếu là giá trị mẫu hoặc `demo-*`.
