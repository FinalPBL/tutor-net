# Review & Reputation Service

Service `review-service` (bounded context Review & Reputation), Java 21+, Spring Boot,
PostgreSQL riêng `review_db`. Được khởi tạo bằng `scripts/create-service.ps1`.

## Nghiệp vụ

- Learner của Learning Relationship, có ít nhất một session COMPLETED, được tạo một review.
  Relationship đã kết thúc vẫn đủ điều kiện nếu có session hoàn thành.
- ID learner và tutor lấy từ bằng chứng của Scheduling; không nhận ID tác giả/tutor từ body.
- Rating nguyên 1–5; trung bình HALF_UP hai chữ số, tính lại từ rating gốc.
- Review không sửa/xóa. Admin chỉ chuyển `VISIBLE` ↔ `HIDDEN`.
- Review HIDDEN vẫn tính điểm, số review và chiếm suất của relationship.
  Mọi API hiện tại trả `comment: null` khi HIDDEN, kể cả Admin, cho đến khi chốt quyền đọc nội dung bị ẩn.
- Đọc yêu cầu đăng nhập. Tutor chưa có review trả `averageRating: null`, `reviewCount: 0`, `updatedAt: null`.
  Điều này không xác nhận tutor tồn tại ở Profile/Identity.

## API

| Method | Path | Hành vi |
|---|---|---|
| POST | `/api/v1/reviews` | Tạo review; 201 + Location |
| GET | `/api/v1/reviews/{id}` | Chi tiết, ẩn comment nếu HIDDEN |
| GET | `/api/v1/tutors/{tutorId}/reviews?page=0&size=20` | Mảng review, mới nhất trước; size 1–100 |
| GET | `/api/v1/tutors/{tutorId}/reputation` | Điểm trung bình và số review |
| PATCH | `/api/v1/admin/reviews/{id}/visibility` | Admin ẩn/khôi phục; gọi lặp không phát event thêm |

Body tạo: `{"learningRelationshipId":"<uuid>","rating":5,"comment":"Nội dung"}`.
Comment tùy chọn, tối đa 10000 ký tự. Body kiểm duyệt: `{"status":"HIDDEN"}` hoặc `VISIBLE`.
Lỗi chuẩn RFC 9457: 400 input sai, 401 chưa xác thực, 403 thiếu quyền/không đủ điều kiện,
404 không có review, 409 review trùng, 503 không xác minh được eligibility.
Xem [OpenAPI](docs/review/openapi.json).

## Database và transaction

[Migration nghiệp vụ](src/main/resources/db/migration/core/V2__review_reputation.sql)
định nghĩa `reviews`, `tutor_reputation_summaries` với các cột/index trong ảnh,
thêm UNIQUE relationship, CHECK rating/status/self-review và khóa phụ id để phân trang ổn định.
ID service ngoài chỉ là tham chiếu logic, không tạo FK xuyên database.

Theo lựa chọn của người dùng, **tái sử dụng `platform_outbox_event`**, không tạo bảng
`outbox_events` riêng. Outbox được bật rõ ràng trong `application.yml`; Kafka vẫn tắt mặc định.
Review + summary + hai event được ghi trong cùng transaction. Khóa dòng summary theo tutor
ngăn lost update, kể cả review đầu tiên; UNIQUE relationship chống tạo trùng đồng thời.
Ẩn/khôi phục chỉ cập nhật status và phát event kiểm duyệt, không sửa summary.

Topic đề xuất `review.events.v1`: `review.created`, `reputation.updated`,
`review.visibility-changed`, envelope version 1 của template. Event không chứa comment.
Outbox bảo đảm at-least-once; consumer cần dedup eventId. `reputation.updated.reviewCount`
có thể dùng để bỏ snapshot cũ trong baseline chỉ thêm review. Đây **chưa phải** producer
cho draft `search.reputation.v1`; cần chốt contract với Search và Notification.

## Chạy và cấu hình

```bash
sh ./mvnw -U -B -ntp clean verify
sh ./mvnw spring-boot:run
```

Cấp database riêng và cấu hình `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` bằng môi trường.
Mặc định `SECURITY_MODE=DENY_ALL`. Để tích hợp Identity, cấu hình rõ:
`SECURITY_MODE=JWT`, `JWT_ISSUER_URI`, `IDENTITY_JWKS_URI`, `IDENTITY_AUDIENCE` (mặc định tutornet-api).
JWT kiểm tra chữ ký RS256, issuer, audience và thời hạn; sub phải UUID.
Mapping admin hiện dùng signed claim `roles: ["ADMIN"]`; cần xác nhận claim này với Identity.
Không có token/secret thật trong repository.

**Scheduling chưa có contract được phê duyệt trong tài liệu cung cấp.** Adapter HTTP là
đề xuất opt-in; mặc định POST review trả 503, không bỏ qua kiểm tra buổi học.
Xem [contract tích hợp và giới hạn](docs/review/integration.md) trước khi cấu hình
`REVIEW_ELIGIBILITY_URL` và `REVIEW_ELIGIBILITY_TOKEN`.
Không cần Kafka để ghi review/outbox; bật `KAFKA_ENABLED=true` và cấu hình
`KAFKA_BOOTSTRAP_SERVERS` khi broker và consumer contract sẵn sàng.

## Kiểm thử

Unit test kiểm tra quyền, eligibility, input, redaction, moderation và lỗi phụ thuộc HTTP.
`ReviewServiceIT` chạy PostgreSQL thật bằng Testcontainers: migration, ghi nguyên tử,
rollback, HALF_UP, unique relationship, hai loại cạnh tranh đồng thời, ẩn/khôi phục.
Docker cần hoạt động để chạy integration test; các test Testcontainers báo skipped nếu thiếu Docker.
Build gate giữ ArchUnit, Spotless và JaCoCo tối thiểu 60% của template.
Kết quả thực tế được ghi trong [verification](docs/review/verification.md).
