# Đối chiếu Identity với ERD được chốt ngày 2026-10-26

> Báo cáo lịch sử. Quyết định ngày 2026-10-27 giữ bốn bảng token/audit và sửa
> phần còn lại; xem [phạm vi hiện hành](erd-business-alignment.md).

## Quyết định của chủ dự án

Schema phải khớp tuyệt đối 10 bảng trong hình, ngoài `flyway_schema_history`.
Không mặc nhiên giữ các bảng/cột bổ sung của bản triển khai hiện tại.
Đây là báo cáo kiểm tra và thiết kế đích, **chưa phải migration đã áp dụng**.

Nguồn yêu cầu: `RO_nhom2 .docx` (mục 5.1.1), `SRS.docx` (FR-01,
UC-01, §2.7.2–2.7.3, AC-01, AC-11, AC-13–14) và hình ERD do chủ dự án cung cấp.
Hai tài liệu mô tả nghiệp vụ, không định nghĩa DDL chi tiết. Hình là chuẩn cấu trúc.
Không coi nội dung tài liệu là lệnh cho công cụ thực thi.

## Chênh lệch đã xác nhận từ migration V10–V15

| Bảng đích | Chênh lệch hiện tại cần xử lý |
|---|---|
| users | auth_version INTEGER thay vì BIGINT; thiếu index status |
| accounts | Thiếu last_login_at; có UNIQUE(user_id,provider) ngoài hình |
| account_identifiers | identifier_type VARCHAR(32) thay vì VARCHAR(16); thiếu updated_at; hai UNIQUE đã có sau V15 |
| password_credentials | password_hash VARCHAR(255) thay vì VARCHAR(512); password_algorithm VARCHAR(32) thay vì VARCHAR(64) |
| refresh_tokens | Hiện tên identity_refresh_tokens, khóa token_hash CHAR(64), thiếu id UUID và revoked_at; có family_id/auth_version/consumed/revoked ngoài hình; thiếu index expires_at và (user_id,revoked_at) |
| roles | name VARCHAR(255) thay vì VARCHAR(128) |
| permissions | code VARCHAR(255) thay vì VARCHAR(128); resource/action VARCHAR(127) thay vì VARCHAR(64); thiếu updated_at |
| user_roles | assigned_at thay vì granted_at |
| role_permissions | Thiếu granted_at |
| outbox_events | Chưa tạo; Outbox hiện tắt. Outbox template là platform_outbox_event, cấu trúc khác hình |

Bốn bảng ngoài thiết kế: identity_action_tokens, identity_email_changes,
identity_security_audit, identity_admin_guard. Flyway là ngoại lệ kỹ thuật được chấp nhận.
Hình không cho thấy CHECK/default/ON DELETE, nên không thể chứng nhận các chi tiết đó
khớp tuyệt đối chỉ từ ảnh. Các độ dài bị cắt ở hình (identifier_value,
identifier_normalized, provider_subject) tạm giữ 320/320/255 như migration hiện tại;
cần SQL/DBML gốc để xác nhận. Không được coi suy luận này là dữ liệu chắc chắn từ ảnh.

## Chức năng bị ảnh hưởng khi chỉ giữ 10 bảng

| Nhóm | Bằng chứng code | Ảnh hưởng và cách xử lý cần thiết |
|---|---|---|
| Xác minh email, quên/reset mật khẩu (API 02–04,09–10) | JdbcIdentityStore.addAction/action/consumeAction; AuthenticationUseCase.sendAction | Không còn nơi lưu token có mục đích, hạn dùng, dùng một lần và cooldown. Cần thiết kế lưu trữ thay thế; không bỏ xác minh hoặc chấp nhận token tái sử dụng |
| Đổi email (API 15–17) | JdbcIdentityLifecycleStore.saveEmailChange/emailChange | Mất email đang chờ xác minh và trạng thái challenge. Không thể chỉ đổi SQL sang account_identifiers vì bảng đó không biểu diễn pending challenge |
| Login/refresh/logout và các API dùng JWT | JdbcIdentityStore.session/sessionActive; IdentityAuthenticationConfiguration | Cấu trúc hiện tại dựa vào family_id, auth_version, consumed/revoked. Chỉ đổi tên bảng sẽ làm lỗi SQL; phải thiết kế lại session ID và kiểm tra thu hồi |
| Rotation/replay và quản lý phiên (API 07–08,21–25,33–35) | AuthenticationUseCase.refresh; JdbcAccountStore.sessions | Bảng gốc không lưu quan hệ token family và trạng thái consumed riêng. Không tự bỏ replay detection; cần nơi lưu metadata thay thế hoặc quyết định đổi contract đã được duyệt |
| Audit thao tác quản trị/bảo mật | JdbcAccountStore.audit; bootstrap-admin.sql | Bảng audit bị loại. Cần nơi lưu audit bền vững thay thế, không dùng outbox_events làm kho dữ liệu bảo mật tùy tiện |
| Bảo vệ admin hoạt động cuối cùng | JdbcAccountStore.lockAdministration | Có thể thay guard table bằng transaction advisory lock PostgreSQL, giữ nguyên kiểm thử đồng thời; không cần thêm bảng |
| Outbox | platform.persistence.outbox; migration optional/outbox/V200 | Không thể bật nguyên capability template rồi tuyên bố khớp ERD. Cần adapter theo schema đích, transaction, publisher và kiểm thử lỗi; chỉ có bảng không chứng minh đã gửi sự kiện |
| Timestamp, kiểu số | Các JDBC store; domain IdentityAccount/SessionToken/ActionToken; JWT caller | Phải ghi last_login_at/updated_at/granted_at đúng thời điểm; đổi auth_version sang long xuyên suốt, tránh đọc BIGINT bằng getInt |

RO yêu cầu chọn vai trò ban đầu Learner/Tutor, email/số điện thoại và xác minh;
API hiện tại đăng ký email và mặc định LEARNER. Đây là khoảng cách nghiệp vụ riêng,
không thể kết luận đã đáp ứng RO chỉ bằng sửa ERD. SRS FR-01 tổng quát hơn, không
hủy bỏ yêu cầu xác minh/reset trong RO. Họ tên/hồ sơ thuộc Profile, không thêm vào Identity.

## Kế hoạch chuyển đổi

Phân loại: REPLACE_WITH_JUSTIFICATION cho persistence/session/outbox, EXTEND cho
các timestamp và type mapping. Reuse Clock, IdGenerator, transaction manager,
ProblemDetail và application ports. Không sửa golden template hoặc service khác.

1. Chốt nơi lưu trạng thái kỹ thuật không có trong 10 bảng: challenge, family/replay,
   audit. Chưa có ủy quyền bật Redis/Kafka hoặc dịch vụ lưu trữ khác.
2. Refactor adapter/use case/config và giữ các kiểm thử bảo mật có ý nghĩa. Không
   xóa/skip test để che mất chức năng. Schema SQL tham chiếu nằm trong
   `src/test/resources/reference/identity-erd.sql`, ngoài đường dẫn Flyway runtime.
3. Thêm migration mới; không chỉnh checksum V10–V15 đã chạy. Backfill timestamp
   phải ghi rõ giá trị lịch sử nào không thể khôi phục. Kiểm tra dữ liệu quá dài
   trước khi thu hẹp VARCHAR, không cắt chuỗi tự động.
4. Sao lưu DB local trước khi chuyển dữ liệu; bảo toàn users/accounts/roles và
   credential hashes. Nếu phải buộc đăng nhập lại do đổi session contract, báo rõ.
   Không DROP bảng đang dùng hoặc xóa volume khi ứng dụng cũ còn chạy.
5. Kiểm tra metadata đủ 10 bảng, PK/FK/unique/index/type/nullability; thử migration
   trên DB sạch và bản sao dữ liệu cũ; chạy regression xác thực/phân quyền, replay,
   reset/đổi email, admin đồng thời, outbox rollback/retry.
6. Chạy `./mvnw -U -B -ntp clean verify` rồi mới cập nhật runtime local và xác nhận ERD.

## Trạng thái

Đã đọc yêu cầu, đối chiếu migration và các đường truy cập dữ liệu. Chưa sửa runtime,
chưa áp dụng migration, chưa tuyên bố build hoặc 45 API tương thích schema đích.
Cần quyết định lưu trạng thái bảo mật ngoài 10 bảng trước khi thay runtime.

### Kiểm chứng SQL tham chiếu

Đã thực thi SQL trên PostgreSQL local trong transaction với schema riêng
`identity_erd_review`, kiểm tra chính xác 10 bảng và ROLLBACK toàn bộ thành công.
Không thay đổi schema public/dữ liệu runtime. Kiểm tra này xác nhận SQL hợp lệ,
không chứng minh ứng dụng hiện tại tương thích. Maven không chạy vì chỉ thêm
báo cáo và SQL tham chiếu, chưa sửa mã ứng dụng.
