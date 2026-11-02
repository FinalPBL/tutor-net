# Identity Service — TutorNET

**Cập nhật: 02/11/2026** · **Phạm vi: `services/identity-service`**

Identity Service quản lý **danh tính và quyền truy cập** của TutorNET: đăng ký,
xác minh email, mật khẩu, đăng nhập (LOCAL và Google), phiên đăng nhập, khoá tài
khoản và phân quyền theo role/permission. Service có PostgreSQL riêng, không lưu
hồ sơ Tutor/Learner (thuộc profile-service) và không đọc database của service khác.

Trạng thái: backend, tài liệu API và công cụ chạy/kiểm thử local đã có. Giao diện
frontend cho các luồng này chưa hoàn thành.

## 1. Tổng quan kết quả

| Hạng mục | Kết quả |
|---|---|
| API đã triển khai | **45 API** (không tính route alias và JWKS) |
| Smoke test trên stack local (27/10) | 42 API, 73 HTTP checks đạt |
| Unit và architecture tests (02/11) | 207 tests đạt |
| Integration tests (02/11) | `AuthenticationFlowIT` 31 tests, `IdentityErdMigrationIT` 1 test đạt |
| Database | 14 bảng; migration mới nhất **V18** |

Ba API Google (06/19/20) mới được kiểm thử bằng token ký với khoá thử, chưa thử
với tài khoản Google thật. Ngày 02/11 mới chạy lại hai integration test ở trên,
chưa chạy lại toàn bộ bộ integration test và smoke test.

## 2. Chức năng

### 2.1. Đăng ký và xác minh email
- Chuẩn hoá email, kiểm tra mật khẩu: tối thiểu 15 ký tự, tối đa 72 byte UTF-8,
  chuẩn hoá NFC. Mật khẩu băm bằng BCrypt cost 12.
- Tạo user, tài khoản LOCAL, định danh email, mật khẩu và gán role `LEARNER`.
- Gửi link xác minh (hạn mặc định 24 giờ); DB chỉ lưu bản băm SHA-256 của token.
- Gửi lại link có thời gian chờ 60 giây; link mới làm link cũ mất hiệu lực.
- Email chưa xác minh thì không đăng nhập được.
- **Chống chiếm email trước khi chủ thật đăng ký (02/11):** đăng ký lại một
  email chưa xác minh sẽ thay mật khẩu cũ và vô hiệu mọi token đã phát. Người
  đăng ký trước mà không sở hữu email sẽ mất quyền truy cập.

### 2.2. Đăng nhập, refresh token và đăng xuất
- Đăng nhập bằng email hoặc username cùng mật khẩu. Sai thông tin vẫn chạy một
  phép so mật khẩu giả để không lộ email nào tồn tại qua thời gian phản hồi.
- Access token JWT ký RS256, hạn 10 phút. Refresh token ngẫu nhiên, hạn tuyệt
  đối 30 ngày (refresh không kéo dài thêm).
- **Xoay vòng refresh token:** mỗi lần refresh, token cũ bị đánh dấu `consumed`.
  Dùng lại token đã consumed thì cả family bị thu hồi, và việc thu hồi vẫn được
  lưu dù request trả lỗi.
- Mỗi request đều đối chiếu access token với DB (`auth_version`, trạng thái user,
  phiên còn sống), nên khoá tài khoản hay đổi mật khẩu có hiệu lực ngay.
- Đăng xuất thu hồi family của refresh token.

### 2.3. Bảo mật tài khoản
- Quên mật khẩu, đặt lại bằng link một lần (hạn 15 phút); đổi mật khẩu cần
  mật khẩu hiện tại. Cả hai đều tăng `auth_version` và đăng xuất mọi phiên.
- Đặt và đổi username, kiểm tra username còn trống.
- Đổi email: gửi link tới email mới, chỉ đổi sau khi xác nhận.
- Đăng nhập, liên kết và gỡ liên kết Google. Không tự gộp tài khoản theo email.

### 2.4. Quản lý phiên
- Xem, xem chi tiết và thu hồi một phiên, các phiên khác hoặc tất cả phiên.
- Admin, hoặc người được giao quyền, xem và thu hồi phiên của người khác.
- API không bao giờ trả token gốc hay bản băm của token.

### 2.5. Quản trị và phân quyền
- Role: `ADMIN`, `TUTOR`, `LEARNER`. Permission vận hành: `identity.users.read`,
  `identity.users.status`, `identity.sessions.read`, `identity.sessions.revoke`.
- Admin quản lý trạng thái tài khoản (lock/unlock, disable/enable), gán và thu
  hồi role, gán permission cho role. Role `ADMIN` luôn có đủ quyền và không gỡ
  permission khỏi ADMIN được.
- Quyền được kiểm tra trực tiếp từ DB ở mỗi thao tác, không dựa vào claim trong JWT.
- Không cho khoá, hạ quyền hay vô hiệu hoá admin cuối cùng, kể cả khi nhiều
  thao tác chạy đồng thời (advisory lock PostgreSQL).
- **Bảo vệ tài khoản ADMIN (02/11):** người chỉ có permission vận hành, không có
  role ADMIN, không lock, disable hay thu hồi phiên của ADMIN được (trả 403).
- Thao tác bảo mật và quản trị được ghi vào `identity_security_audit`.
- Tạo admin đầu tiên bằng `scripts/bootstrap-admin.sql` từ một tài khoản LOCAL
  đã xác minh. Không có mật khẩu admin mặc định.

### 2.6. Tích hợp với service khác
- `GET /.well-known/jwks.json`: khoá công khai để service khác tự kiểm tra JWT.
- `GET /internal/v1/users/{id}/access-context`: trả role và trạng thái mới nhất,
  chỉ client `profile-service` gọi được (Basic auth riêng; JWT người dùng bị từ chối).
- Chưa kiểm chứng luồng end-to-end Identity–Profile; chưa phát sự kiện tạo Profile.

## 3. Danh sách 45 API

| Nhóm | API ID | Nội dung |
|---|---|---|
| Xác thực cơ bản | 01–08, 11 | Health, đăng ký, xác minh/gửi lại email, login LOCAL/Google, refresh, logout, thông tin người dùng |
| Mật khẩu và email | 09–10, 12, 15–17 | Quên/reset/đổi mật khẩu, yêu cầu/xác nhận/gửi lại đổi email |
| Username | 13–14 | Kiểm tra và đổi username |
| Tài khoản liên kết | 18–20 | Xem, liên kết và gỡ Google |
| Phiên cá nhân | 21–25 | Xem và thu hồi phiên |
| Quản trị tài khoản | 26–35 | Tự disable, quản trị trạng thái tài khoản và phiên |
| Phân quyền | 36–44 | Danh mục và gán/thu hồi role, permission |
| Tích hợp service | 45 | Access-context cho Profile |

Chi tiết method, path, request và response: [api-identify.md](docs/identity/api-identify.md)
và [openapi.yaml](docs/identity/openapi.yaml).

## 4. Kiến trúc

```text
Controller → Port (in) → Use case → Port (out) → JDBC adapter → PostgreSQL
```

- `adapter/in/web`: controller, kiểm tra cấu trúc request, chuyển lỗi thành ProblemDetail.
- `application/usecase`: nghiệp vụ (`AuthenticationUseCase`, `AccountUseCase`,
  `IdentityLifecycleUseCase`). Mỗi method chạy trong một transaction.
- `domain`: quy tắc thuần, không phụ thuộc Spring (chuẩn hoá email, chính sách mật khẩu).
- `adapter/out`: JDBC store, phát token, BCrypt, gửi mail SMTP, xác minh Google.
- Mọi thao tác ghi đều khoá dòng `users` trước (`SELECT ... FOR UPDATE`) để
  tránh xung đột giữa refresh, reset và logout. Thao tác quản trị lấy thêm
  advisory lock trước khi khoá user.

## 5. Database

| Nhóm | Bảng |
|---|---|
| Tài khoản | `users`, `accounts`, `account_identifiers`, `password_credentials` |
| Phân quyền | `roles`, `permissions`, `user_roles`, `role_permissions` |
| Token và audit | `identity_refresh_tokens`, `identity_action_tokens`, `identity_email_changes`, `identity_security_audit` |
| Hạ tầng | `outbox_events`, `flyway_schema_history` |

Mô hình: một **user** có nhiều **account** (mỗi account là một cách đăng nhập:
LOCAL, GOOGLE); mỗi account có các **identifier** (email, username) và tối đa một
mật khẩu. Quyền đi theo chuỗi user → role → permission.

| Migration | Nội dung |
|---|---|
| V10–V12 | Bảng tài khoản, phân quyền, seed role |
| V13 | Refresh token và action token |
| V14 | Audit bảo mật |
| V15 | Đổi email, permission vận hành |
| V16 | Đồng bộ 8 bảng nghiệp vụ theo bản thiết kế ERD |
| V17 | `outbox_events` (chỉ khi bật `identity.outbox.schema-enabled`) |
| **V18** (02/11) | `auth_version` ở 3 bảng token đổi sang `BIGINT`; thêm index `expires_at` cho refresh token và action token |

Bản thiết kế ERD ban đầu có 9 bảng. Phần khác biệt (cấu trúc `refresh_tokens`, 4
bảng bổ sung) và lý do được ghi trong
[erd-business-alignment.md](docs/identity/erd-business-alignment.md).

`outbox_events` hiện chỉ có bảng, chưa có code ghi hay phát sự kiện.

## 6. Chạy local

```bash
cd services/identity-service
python3 scripts/prepare-local.py   # chỉ lần đầu: tạo .local/runtime.env và khoá ký
docker compose --env-file .local/runtime.env -f compose.local.yaml up -d --wait   # PostgreSQL + Mailpit
./mvnw -B -ntp clean verify        # build gate: unit + integration test (cần Docker)
bash scripts/run-local.sh          # chạy service, chi tiết: docs/identity/local-runtime.md
```

| Thành phần | Địa chỉ |
|---|---|
| API và Swagger | http://localhost:8081/swagger-ui/index.html |
| Mailpit (xem email thử) | http://localhost:58025 |
| PostgreSQL | `localhost:55435`, database/user `identity_local`, mật khẩu trong `.local/runtime.env` |

Không đưa `.local/` (mật khẩu, private key, báo cáo runtime) lên Git. Các script
smoke tạo dữ liệu và đổi quyền/phiên, chỉ chạy trên môi trường thử.

**Nâng cấp DB:** dừng bản app cũ và sao lưu PostgreSQL trước khi chạy JAR mới,
vì Flyway tự áp dụng migration lúc khởi động. Môi trường đã có V18 mà chưa bật
outbox thì sau này không bật V17 được nếu không cấu hình `outOfOrder`.

## 7. Vấn đề còn tồn tại

Từ đợt review code ngày 01/11 (đã sửa: chiếm email trước, bảo vệ ADMIN, V18):

| Mức | Vấn đề |
|---|---|
| Cao | Chưa giới hạn số lần thử login/register/quên mật khẩu |
| Trung bình | Gửi mail bên trong transaction: giữ khoá trong lúc chờ SMTP, có thể lộ email đã đăng ký qua thời gian phản hồi |
| Trung bình | `GET /auth/me`, access-context và các API admin chỉ đọc vẫn khoá dòng hoặc lấy advisory lock |
| Trung bình | Mỗi request internal tốn một phép BCrypt cost 12 |
| Trung bình | Kiểm tra access token truy vấn DB ở mọi request (cần ghi nhận trong ADR) |
| Thấp | Gán permission đăng xuất mọi user của role; N+1 query khi liệt kê user; gọi Google trong transaction; reset mật khẩu không đánh dấu email đã xác minh; thời hạn đổi email cố định trong code; thiếu unit test cho `AccountUseCase`, `IdentityLifecycleUseCase` |
| Vận hành | Có index `expires_at` nhưng chưa có job dọn token hết hạn |

Chưa làm hoặc chưa kiểm chứng:

| Hạng mục | Trạng thái |
|---|---|
| Google | Chưa thử với Client ID và tài khoản thật |
| Frontend | Lệch contract: field `identifier`/`email` khi login, OTP hay link xác minh, độ dài mật khẩu, chọn role khi đăng ký |
| Đăng ký mở rộng | Chưa chọn role, chưa hỗ trợ số điện thoại |
| Lưu token phía client | Chưa có HttpOnly cookie |
| Email thật | Local dùng Mailpit, chưa thử SMTP bên ngoài |
| Production | Chưa có quy trình xoay khoá, load test, security audit |

## 8. Tài liệu

| Nội dung | Đường dẫn |
|---|---|
| Chạy và kiểm thử local | [local-runtime.md](docs/identity/local-runtime.md) |
| Hành vi xác thực chi tiết | [authentication.md](docs/identity/authentication.md) |
| Danh sách API | [api-identify.md](docs/identity/api-identify.md) |
| OpenAPI | [openapi.yaml](docs/identity/openapi.yaml) |
| Postman | [identity-45.postman_collection.json](postman/identity-45.postman_collection.json) |
| Kết quả kiểm chứng | [verification.md](docs/identity/verification.md) |
| ERD và migration | [erd-business-alignment.md](docs/identity/erd-business-alignment.md) |
