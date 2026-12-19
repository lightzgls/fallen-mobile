# Tích hợp với backend fallEN

Đối chiếu repo [lightzgls/fallEN](https://github.com/lightzgls/fallEN), baseline
`0e77349`, kiểm tra ngày 05/11/2026. Source chuẩn cho request là
`functions/src/contracts/`; response và xử lý ở `services/`,
`infrastructure/`; tên export trong `functions/src/index.ts`.

## Môi trường local

Backend dùng Firebase project `demo-fallen`, Functions region
`asia-southeast1`. Android Emulator truy cập máy phát triển bằng
`10.0.2.2`; khi dùng `adb reverse` có thể dùng `127.0.0.1`.

| Dịch vụ | Cổng máy phát triển |
| --- | ---: |
| Firebase Auth emulator | 9099 |
| Functions emulator | 5001 |
| Firestore emulator | 8080 |
| Storage emulator | 9199 |

Chạy backend và seed theo README ở repo `fallEN`. Mobile hiện dùng
`FirebaseLearningStore` qua Firebase Callable; debug khởi tạo một Firebase app
có tên riêng và trỏ Auth/Functions tới emulator trước khi gọi dịch vụ. Tra cứu
và học chạy trên thiết bị, không gọi backend; tài khoản đồng bộ qua
`syncLearnerData` (xem [kiến trúc](architecture.md#sync)). Bản phát hành dùng Firebase resources và App Check của project đã
đăng ký.

Không đưa service-account JSON hoặc credential IAM vào app.
Firebase SDK xử lý Auth; Callable nhận UID từ token và backend kiểm tra
App Check/ACTIVE/ownership. Không tự truyền UID, role hoặc score trong request.

## Callable learner đang dùng

| Guest/public lookup | `findWords`, `getWord`, `getWordVersion`, `findConnections`, `getPublishedDecks` |
| Authenticated content | `getImageAsset` |
| Authenticated learning | `getStudySource`, `getSavedWords`, `getSavedWordCount`, `getDueWords`, `getRatingContext` |
| Authenticated mutations | `saveWord`, `removeWord`, `startStudy`, `startReview`, `saveRating`, `endStudy`, `getCommandStatus` |

`getSpeech` is an admin-only content configuration endpoint and is not part of
the learner adapter. Device TTS uses the word's configured `speechText`.

`findWords` nhận query tối đa 100 ký tự, pageSize 1–50 (mặc định 20), trả
`{items,releaseId,cursor?}`. Giữ releaseId cho các lượt phân trang; DTO kết
quả có `wordId`, `wordVersion`, `spelling`, `phonetic?`, `meanings`,
`matchType`. Đọc chi tiết vẫn phải đối chiếu response thực tế của `getWord`;
không giả định mọi API đều dùng cùng tên `version`/`wordVersion`.

Meaning có `id`, `partOfSpeech`, `text`, cặp `example`/`exampleTranslation`
và các trường ảnh tùy chọn. Không dùng spelling làm canonical wordId;
alias và biến thể có thể cùng trỏ về một từ gốc.

## Đồng bộ request và trạng thái

Mutations dùng commandId (rating dùng eventId) cùng payload
và expected-version đã chốt. Nếu mất kết nối khi ghi, giữ ID/payload cũ và
đối chiếu `getCommandStatus` trước khi tạo thao tác mới. Không tự tăng điểm,
SRS hoặc quota từ phản hồi tạm.

Lỗi nghiệp vụ nằm trong `FirebaseFunctionsException.details.code`, ví dụ
`CONFLICT`, `ACCOUNT_DELETING`, `DICTIONARY_NOT_READY`,
`RELEASE_UNAVAILABLE`, `VALIDATION_FAILED`. Không lấy nội dung message để
phân nhánh nghiệp vụ. Thay đổi hợp đồng phải cập nhật cả hai repo trong
cùng đợt triển khai; repo mobile không chứa bản sao backend để chạy riêng.
