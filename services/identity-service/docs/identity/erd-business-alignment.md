# Đồng bộ bảng nghiệp vụ theo ERD (2026-10-27)

Quyết định mới thay thế yêu cầu chỉ giữ 10 bảng trong báo cáo trước:
giữ nguyên schema `identity_refresh_tokens`, `identity_action_tokens`,
`identity_email_changes`, `identity_security_audit`; sửa tám bảng nghiệp vụ còn lại
và tạo `outbox_events` theo hình. Phân loại EXTEND cho persistence hiện có,
REPLACE_WITH_JUSTIFICATION cho khóa quản trị (bỏ bảng ngoài ERD).

## Migration

- V16: thêm users.status index; users.auth_version BIGINT; thêm accounts.last_login_at;
  bỏ unique(user_id,provider) ngoài hình (luồng link Google vẫn kiểm tra và khóa quản trị);
  sửa độ dài identifier/password/role/permission; bổ sung updated_at;
  đổi assigned_at thành granted_at và bổ sung role_permissions.granted_at.
- Bốn bảng được loại trừ không đổi cột, dữ liệu hay constraint. Java đọc version
  bằng long; các cột version của token vẫn INTEGER theo yêu cầu giữ schema, nên
  không thể phát token với version vượt giới hạn INTEGER. DB từ chối và transaction rollback.
- Khóa quản trị dùng `pg_advisory_xact_lock(73194001)` thay `identity_admin_guard`;
  script bootstrap và ứng dụng dùng cùng khóa, giữ kiểm soát admin cuối cùng.
- V17 nằm ở optional/identity-outbox, được bật rõ bằng
  `identity.outbox.schema-enabled: true` cho Identity theo yêu cầu người dùng.
  Đây là ngoại lệ schema theo yêu cầu trực tiếp, không bật capability publisher
  `platform.messaging.outbox.enabled` vì nó tạo bảng khác ERD. Không bật Kafka.
  Chưa có nghiệp vụ enqueue/publisher dùng bảng này; không tuyên bố đã có delivery guarantee.

Không sửa V10–V15 đã áp dụng. Không tự cắt dữ liệu quá dài: migration sẽ thất bại
và rollback nếu không phù hợp VARCHAR đích. Giữ CHECK/default/FK delete policy
hiện có vì hình không định nghĩa các chi tiết này. Ba độ dài bị cắt trong hình
vẫn giữ 320/320/255 như reference đã ghi rõ.

Timestamp được ghi từ Clock khi INSERT/UPDATE định danh, login LOCAL/GOOGLE,
gán role và permission. Refresh không thay last_login_at. Quyền/role chưa có API
sửa định nghĩa; writer tương lai phải ghi updated_at khi sửa. Không thêm trigger
hoặc giả định DEFAULT tự cập nhật timestamp.

Dữ liệu cũ: last_login_at để NULL vì không có lịch sử đáng tin cậy;
account_identifiers.updated_at dùng verified_at nếu có, nếu không dùng created_at;
permissions.updated_at dùng created_at; role_permissions.granted_at dùng thời điểm
migration vì trước đây không lưu thời điểm gán. Các giá trị backfill không phải
lịch sử thay đổi được khôi phục đầy đủ.

## Vận hành

Dừng phiên bản app cũ trước khi migrate (đổi tên granted_at và cơ chế khóa là
thay đổi không tương thích với writer cũ). Sao lưu PostgreSQL trước khi khởi động
JAR mới để Flyway áp dụng V16/V17. Không dùng DROP volume hoặc Flyway repair.
Trong DBeaver refresh schema public sau migration.

## Kiểm thử

IdentityErdMigrationIT: nâng từ V15 có dữ liệu; so sánh cột với SQL reference cho
chín bảng; bảo toàn dữ liệu refresh token và metadata bốn bảng được loại trừ.
AuthenticationFlowIT: xác minh email cập nhật timestamp, login thất bại không ghi
last_login_at, login thành công ghi timestamp và refresh không thay đổi nó;
giữ nguyên các kiểm thử replay, thu hồi phiên và admin đồng thời.

## Kết quả xác minh ngày 2026-10-27

- `./mvnw -U -B -ntp clean verify`: BUILD SUCCESS; 207 unit/architecture tests
  và 42 integration tests, 0 failures/errors/skipped.
- PostgreSQL local identity_local: Flyway V16/V17 success; 14 bảng public gồm
  tám bảng nghiệp vụ, bốn bảng giữ nguyên, outbox_events và flyway_schema_history.
- So sánh số hàng và checksum toàn bộ dữ liệu trước/sau nâng cấp của bốn bảng
  token/audit: không thay đổi. Ứng dụng mới khởi động, `/actuator/health` trả UP.
- Backup trước migration: `.local/backups/identity-before-erd-20261026T233136Z.dump`
  (UTC trong tên file; quyền 0600; không đưa vào Git).

## Khác biệt có chủ ý so với bản thiết kế ban đầu (cập nhật 2026-11-02)

Bản vẽ ERD ban đầu có 9 bảng (`users`, `accounts`, `account_identifiers`,
`password_credentials`, `roles`, `permissions`, `user_roles`, `role_permissions`,
`refresh_tokens`). Schema thực tế giữ nguyên 8 bảng nghiệp vụ theo hình và có các
khác biệt sau. Cập nhật bản vẽ theo bảng này.

### `refresh_tokens` → `identity_refresh_tokens`

| Thiết kế | Thực tế | Lý do |
|---|---|---|
| `id uuid` PK, `token_hash varchar(512)` unique | `token_hash char(64)` PK | SHA-256 hex luôn 64 ký tự và đã duy nhất |
| `revoked_at timestamptz?` | `revoked boolean` | Chỉ cần trạng thái thu hồi |
| — | `family_id uuid` | Gom token của một lần đăng nhập để xoay vòng refresh, thu hồi cả chuỗi khi phát hiện reuse, và liệt kê phiên |
| — | `consumed boolean` | Token đã đổi lấy token mới; dùng lại ⇒ reuse ⇒ thu hồi family |
| — | `auth_version bigint` | Đổi mật khẩu/role/trạng thái ⇒ token cũ hết hiệu lực |
| index `user_id`, `expires_at` | có (expires_at từ V18) | |
| index `(user_id, revoked_at)` | không có | Cột `revoked_at` không tồn tại |
| — | index `family_id` | Thu hồi theo family |

### Bảng bổ sung ngoài bản vẽ

| Bảng | Lý do |
|---|---|
| `identity_action_tokens` | Token một lần cho link xác minh email và đặt lại mật khẩu; gửi lại sẽ vô hiệu link cũ và chặn gửi lặp trong 60 giây |
| `identity_email_changes` | Yêu cầu đổi email đang chờ xác nhận (một yêu cầu mỗi user) |
| `identity_security_audit` | Nhật ký thao tác bảo mật/quản trị: ai, làm gì, với ai, lý do |
| `outbox_events` | Bảng outbox theo hình, bật bằng `identity.outbox.schema-enabled` (V17) |

Đã cân nhắc thay hai bảng token/đổi email bằng token tự ký để bám bản vẽ; giữ bảng
vì cần vô hiệu link cũ khi gửi lại, chống spam gửi mail, thu hồi link không đăng xuất
user, không lộ userId/email trong URL và không phải quản lý thêm khoá bí mật.

### V18

- `auth_version` của `identity_refresh_tokens`, `identity_action_tokens`,
  `identity_email_changes` đổi INTEGER → BIGINT cho cùng kiểu với `users.auth_version`.
  Thay quyết định "giữ nguyên schema bốn bảng" ở trên; giá trị cũ được giữ nguyên.
- Thêm index `expires_at` cho `identity_refresh_tokens` (có trong bản vẽ) và
  `identity_action_tokens`. Chưa có job dọn token hết hạn.
- Flyway mặc định không chạy migration lùi phiên bản: môi trường đã áp dụng V18 mà
  chưa bật `identity.outbox.schema-enabled` thì về sau không bật V17 được nếu không
  cấu hình `outOfOrder`.
