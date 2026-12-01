# Identity Service — TutorNET

**Cập nhật: 01/12/2026** · **Nhánh: `fix/identity-v2`** · **Phạm vi: `services/identity-service`**

Identity Service quản lý **danh tính và quyền truy cập** của TutorNET: đăng ký, xác minh
email, mật khẩu, đăng nhập (LOCAL và Google), phiên đăng nhập, khoá tài khoản và phân quyền
theo role/permission. Service có PostgreSQL riêng, không lưu hồ sơ Tutor/Learner (thuộc
profile-service) và không đọc database của service khác.

Tài liệu gồm ba phần chính:

1. [Service làm được gì](#1-service-làm-được-gì)
2. [Các lỗi đã sửa](#2-các-lỗi-đã-sửa)
3. [Cách thực hiện bản sửa](#3-cách-thực-hiện-bản-sửa)

---

## 1. Service làm được gì

### 1.1. Đăng ký và xác minh email
- Chuẩn hoá email; mật khẩu tối thiểu 15 ký tự, tối đa 72 byte UTF-8, chuẩn hoá NFC, băm BCrypt cost 12.
- Tạo user, tài khoản LOCAL, định danh email, mật khẩu và gán role `LEARNER`.
- Gửi link xác minh (hạn 24 giờ). DB chỉ lưu bản băm SHA-256 của token.
- Gửi lại link có thời gian chờ 60 giây; link mới làm link cũ mất hiệu lực.
- Email chưa xác minh thì không đăng nhập được.
- **Đăng ký lại email chưa xác minh:** vô hiệu mật khẩu cũ và mọi action token, gửi link
  reset (hạn 15 phút) để chủ hộp thư tự đặt mật khẩu. Reset thành công đồng thời xác minh
  email. Hành động này giới hạn **60 giây/tài khoản**.
- Job dọn tài khoản chưa xác minh chạy mỗi giờ, bỏ qua tài khoản còn link xác minh **hoặc
  link reset** chưa dùng và chưa hết hạn.

### 1.2. Đăng nhập, refresh token, đăng xuất
- Đăng nhập bằng email hoặc username. Sai thông tin vẫn chạy phép so mật khẩu giả để không
  lộ email tồn tại qua thời gian phản hồi.
- Access token JWT RS256 hạn 10 phút; refresh token hạn tuyệt đối 30 ngày.
- Xoay vòng refresh token: dùng lại token đã dùng thì cả family bị thu hồi.
- Mỗi request đối chiếu access token với DB (`auth_version`, trạng thái user, phiên), nên
  khoá tài khoản hay đổi mật khẩu có hiệu lực ngay ở request tiếp theo tại Identity.
- Đăng xuất thu hồi family của refresh token.

### 1.3. Bảo mật tài khoản
- Quên/đặt lại mật khẩu bằng link một lần; đổi mật khẩu cần mật khẩu hiện tại. Cả hai đăng
  xuất mọi phiên.
- Đặt/đổi username, kiểm tra username còn trống.
- Đổi email: gửi link tới email mới (hạn 30 phút, `identity.auth.email-change-ttl`), dạng
  `<verification-url>#token=<token>&purpose=CHANGE_EMAIL`. Chờ 60 giây chỉ áp dụng khi gửi
  lại cho **cùng** địa chỉ; đổi sang địa chỉ khác thì gửi ngay.
- Đăng nhập, liên kết và gỡ liên kết Google; không tự gộp tài khoản theo email.

### 1.4. Chống brute-force (rate limit)
- Quota theo **IP + nhóm thao tác** (login, register, reset, verify, confirm) và quota tổng
  toàn instance; route alias dùng chung quota. Vượt quota trả HTTP 429 + `Retry-After`.
- IP lấy từ địa chỉ thật của kết nối. Header `X-Forwarded-For`/`Forwarded` chỉ được tin khi
  đến từ proxy nội bộ (`server.forward-headers-strategy: native`).
- Path được decode trước khi so khớp, nên URL percent-encode không vượt được giới hạn.

### 1.5. Quản lý phiên, quản trị và phân quyền
- Xem/thu hồi một phiên, các phiên khác hoặc tất cả phiên; admin xem/thu hồi phiên người khác.
- Role `ADMIN`, `TUTOR`, `LEARNER`; permission vận hành `identity.users.read`,
  `identity.users.status`, `identity.sessions.read`, `identity.sessions.revoke`.
- Admin lock/unlock, disable/enable, gán/thu hồi role và permission. Không thể khoá, hạ quyền
  hay vô hiệu hoá admin cuối cùng (advisory lock PostgreSQL). Người không có role ADMIN không
  tác động được lên tài khoản ADMIN.
- Mọi thao tác bảo mật/quản trị ghi vào `identity_security_audit`.
- Admin đầu tiên tạo bằng `scripts/bootstrap-admin.sql`; không có mật khẩu mặc định.

### 1.6. Tích hợp với service khác
- `GET /.well-known/jwks.json`: khoá công khai để service khác kiểm tra JWT.
- `GET /internal/v1/users/{id}/access-context`: role và trạng thái mới nhất, chỉ client
  `profile-service` gọi được.
- Sự kiện `identity.user.created` qua transactional outbox (topic `identity.user-events.v1`),
  cần bật `identity.provisioning.enabled`, `platform.messaging.outbox.enabled`,
  `platform.messaging.kafka.enabled`.

### 1.7. Danh sách 45 API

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

Chi tiết: [api-identify.md](docs/identity/api-identify.md), [openapi.yaml](docs/identity/openapi.yaml).

---

## 2. Các lỗi đã sửa

### 2.1. 

| # | Lỗi | Hậu quả trước khi sửa | Sau khi sửa |
|---|---|---|---|
| 1 | Đăng ký lại email chưa xác minh không giới hạn tần suất | Kẻ tấn công spam mail nạn nhân và liên tục huỷ link reset, nạn nhân không bao giờ đặt được mật khẩu | Giới hạn 60 giây/tài khoản, giống các API gửi mail khác |
| 2 | Job dọn tài khoản chỉ giữ tài khoản còn link **xác minh** | Đăng ký lại gần hết 24 giờ → tài khoản bị xoá khi link reset vẫn đang chờ dùng | Giữ cả tài khoản còn link **reset** hợp lệ |
| 3 | Rate limit tin header `X-Forwarded-For` của client (`forward-headers-strategy: framework`) | Đổi IP giả mỗi request → brute-force mật khẩu không bị chặn; làm đầy quota tổng chặn luôn người dùng thật | Chỉ tin header từ proxy nội bộ (`native`) |
| 4 | Rate limit so khớp path chưa decode | `POST /api/v1/auth/l%6Fgin` không bị giới hạn nhưng vẫn vào controller login | So khớp trên path đã decode |
| 5 | Đổi email sang địa chỉ khác trong 60 giây bị bỏ qua nhưng báo thành công | Gõ sai rồi sửa ngay → email đúng không nhận được mail; "gửi lại" vẫn gửi tới địa chỉ sai | Chỉ throttle khi gửi lại cùng địa chỉ |

### 2.2. 

| Lỗi | Sau khi sửa |
|---|---|
| Đăng ký lại email chưa xác minh giữ mật khẩu người đăng ký trước | Vô hiệu mật khẩu và token cũ; chủ hộp thư đặt mật khẩu qua link reset |
| Request đã bị giới hạn IP vẫn tiêu hao quota chung | Chỉ tăng bộ đếm tổng khi request qua được quota riêng |
| Link đổi email đi vào API xác minh đăng ký | Fragment `purpose=CHANGE_EMAIL`; web gọi API đổi email có xác thực |

### 2.3. Hardening 04/11/2026

Chi tiết ở [ADR 0004](../../docs/adr/0004-identity-security-and-delivery-hardening.md): rate limit
login/register/quên mật khẩu; SMTP gửi bất đồng bộ qua hàng đợi mã hoá; API đọc không khoá; secret
máy dùng `{sha256}` thay BCrypt; bỏ N+1 khi liệt kê user; xác minh Google ngoài transaction; job dọn
token hết hạn; bổ sung unit test use case.

### 2.4. Vấn đề còn mở (cần đổi contract API, chưa sửa)

- **Dò được email đã đăng ký:** `POST /register` trả 409 `EMAIL_EXISTS` cho email đã xác minh và
  201 kèm `userId`/`accountId` thật cho email chưa xác minh. Đề xuất: luôn trả 202, không kèm ID.
- **Bấm đăng ký hai lần mất mật khẩu đã chọn:** người dùng nhận mail reset thay vì mail xác minh.
  Cần contract phân biệt trường hợp này hoặc UI thông báo rõ.
- Quota rate limit tính theo instance, chưa chống abuse phân tán; Google chưa thử với tài khoản
  thật; chưa có HttpOnly cookie, quy trình xoay khoá, load test.

---

## 3. Cách thực hiện bản sửa

### 3.1. Chi tiết thay đổi code (đợt 2)

**Lỗi 1 — giới hạn đăng ký lại** · [AuthenticationUseCase.java](src/main/java/com/tutornet/identity/application/usecase/AuthenticationUseCase.java)

Trong nhánh `else` của `register()` (email đã tồn tại, chưa xác minh), kiểm tra trước khi reset:

```java
if (store.actionRecentlySent(account.userId(), "RESET_PASSWORD", clock.instant().minusSeconds(60)))
    return new Registration(account.userId(), account.accountId());
```

Trong 60 giây, request không đổi mật khẩu, không huỷ token, không gửi mail; phản hồi giữ nguyên dạng.

**Lỗi 2 — job dọn tài khoản** · [UnverifiedAccountCleanupJob.java](src/main/java/com/tutornet/identity/adapter/in/scheduling/UnverifiedAccountCleanupJob.java)

Điều kiện loại trừ trong câu SQL chọn ứng viên đổi từ
`t.purpose='VERIFY_EMAIL'` thành `t.purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')`.

**Lỗi 3 — header forwarding** · [application.yml](src/main/resources/application.yml)

```yaml
server:
  forward-headers-strategy: native   # trước đây: framework
```

`framework` cài `ForwardedHeaderFilter`, ghi đè `getRemoteAddr()` bằng header của bất kỳ client nào.
`native` dùng `RemoteIpValve` của Tomcat, chỉ nhận header từ IP nội bộ (10/8, 172.16/12, 192.168/16,
127/8, ::1). Nếu đặt sau proxy có IP công khai, cấu hình thêm `server.tomcat.remoteip.internal-proxies`.

**Lỗi 4 — path percent-encode** · [AuthenticationRateLimitFilter.java](src/main/java/com/tutornet/identity/adapter/in/web/auth/AuthenticationRateLimitFilter.java)

```java
private static final UrlPathHelper PATHS = new UrlPathHelper();
...
String path = PATHS.getPathWithinApplication(request);   // trước: getRequestURI() thô
```

`UrlPathHelper` decode và bỏ context path giống cách Spring MVC định tuyến.

**Lỗi 5 — đổi email** · [IdentityLifecycleUseCase.java](src/main/java/com/tutornet/identity/application/usecase/IdentityLifecycleUseCase.java)

Trong `sendEmail()`, điều kiện throttle thêm `previous.get().email().equals(email)`. Địa chỉ khác
thì ghi đè yêu cầu đang chờ và gửi mail ngay.

### 3.2. Test hồi quy

| Test | Kiểm tra |
|---|---|
| `AuthenticationProvisioningEventTest.repeatedRegistrationOfUnverifiedEmailIsThrottled` | Lỗi 1: trong 60 giây không reset, không gửi mail |
| `AuthenticationRateLimitFilterTest.percentEncodedPathIsStillRateLimited` | Lỗi 4: `/api/v1/auth/l%6Fgin` trả 429 khi hết quota |
| `IdentityLifecycleUseCaseTest.emailChangeToDifferentAddressIsNotSwallowedByThrottle` | Lỗi 5: địa chỉ mới nhận mail ngay; gửi lại cùng địa chỉ vẫn bị chờ |

Lỗi 2 và 3 là thay đổi SQL/cấu hình, chưa có test riêng; integration test hiện có vẫn đạt.

### 3.3. Kết quả kiểm chứng

| Hạng mục | Kết quả |
|---|---|
| Unit và architecture tests (01/12, đợt 2) | **246 tests đạt**, 0 lỗi, 0 bỏ qua (tăng 3 so với đợt 1) |
| Integration tests (Testcontainers PostgreSQL/Kafka) | **63 tests đạt** |
| Spotless, JaCoCo coverage check | Đạt |
| `SPRING_PROFILES_ACTIVE=test ./mvnw clean verify` | **BUILD SUCCESS** |

Build chạy trên bản sao cô lập của `services/identity-service` và `contracts/proto`, vì extension
Java của IDE biên dịch đồng thời vào `target/` gây lỗi giả "Unresolved compilation problems".
Chưa chạy lại smoke test trên stack local và luồng SMTP qua trình duyệt.

Chi tiết lịch sử kiểm chứng: [verification.md](docs/identity/verification.md).

### 3.4. Chạy build và chạy local

```bash
sudo systemctl start docker                # build cần Docker
cd services/identity-service
SPRING_PROFILES_ACTIVE=test ./mvnw -B -ntp clean verify   # build gate đầy đủ
python3 scripts/prepare-local.py           # lần đầu: cấu hình, khoá ký, khoá mã hoá email
docker compose --env-file .local/runtime.env -f compose.local.yaml up -d --wait   # PostgreSQL + Mailpit
bash scripts/run-local.sh                  # chạy service
```

| Thành phần | Địa chỉ |
|---|---|
| API và Swagger | http://localhost:8081/swagger-ui/index.html |
| Mailpit | http://localhost:58025 |
| PostgreSQL | `localhost:55435`, database/user `identity_local`, mật khẩu trong `.local/runtime.env` |

Yêu cầu: JDK 21+, Docker đang chạy. Không đưa `.local/` lên Git. Trước khi chạy JAR mới trên DB
cũ, sao lưu PostgreSQL vì Flyway tự migrate lúc khởi động (migration mới nhất **V20**).

---

## 4. Kiến trúc và database

```text
Controller → Port (in) → Use case → Port (out) → JDBC adapter → PostgreSQL
```

- `adapter/in/web`: controller, filter rate limit, ProblemDetail.
- `application/usecase`: `AuthenticationUseCase`, `AccountUseCase`, `IdentityLifecycleUseCase`.
- `domain`: quy tắc thuần (chuẩn hoá email, chính sách mật khẩu).
- `adapter/out`: JDBC store, token, BCrypt, SMTP, xác minh Google.
- Thao tác ghi khoá dòng `users` (`SELECT ... FOR UPDATE`); thao tác quản trị thêm advisory lock.

| Nhóm | Bảng |
|---|---|
| Tài khoản | `users`, `accounts`, `account_identifiers`, `password_credentials` |
| Phân quyền | `roles`, `permissions`, `user_roles`, `role_permissions` |
| Token và audit | `identity_refresh_tokens`, `identity_action_tokens`, `identity_email_changes`, `identity_security_audit` |
| Gửi mail | `identity_mail_deliveries` |
| Hạ tầng | `outbox_events` (tuỳ cấu hình), `flyway_schema_history` |

Khác biệt so với ERD ban đầu: [erd-business-alignment.md](docs/identity/erd-business-alignment.md).

## 5. Tài liệu

| Nội dung | Đường dẫn |
|---|---|
| Chạy và kiểm thử local | [local-runtime.md](docs/identity/local-runtime.md) |
| Hành vi xác thực chi tiết | [authentication.md](docs/identity/authentication.md) |
| Danh sách API | [api-identify.md](docs/identity/api-identify.md) |
| OpenAPI | [openapi.yaml](docs/identity/openapi.yaml) |
| Postman | [identity-45.postman_collection.json](postman/identity-45.postman_collection.json) |
| Kết quả kiểm chứng | [verification.md](docs/identity/verification.md) |
| Tích hợp frontend | [identity-service.md](../../frontend/web/docs/integration/identity-service.md) |
