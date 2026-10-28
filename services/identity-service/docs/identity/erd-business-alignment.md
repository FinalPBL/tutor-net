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
