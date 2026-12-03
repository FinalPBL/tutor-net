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

> **Đăng ký bằng email trước (nhánh `feat/identity-email-first`, 03/12/2026):** `POST /register`
> chỉ nhận email và luôn trả 202; chủ hộp thư đặt mật khẩu qua `POST /registrations/complete`.
> Đây là thay đổi phá vỡ contract (API v2, [ADR 0006](../../docs/adr/0006-identity-email-first-registration.md),
> [hướng dẫn chuyển đổi](docs/identity/email-first-registration.md)).

---

## 1. Service làm được gì

### 1.1. Đăng ký và xác minh email
- `POST /register` chỉ lưu yêu cầu và mail mã hoá, **luôn trả 202**, không tiết lộ email đã có tài khoản.
  Email đã có tài khoản nhận mail hướng dẫn đăng nhập/khôi phục thay vì link đăng ký.
- Chủ hộp thư mở link (hạn 24 giờ) và tự đặt mật khẩu qua `POST /registrations/complete`
  (NFC, ≥15 ký tự, ≤72 byte UTF-8, BCrypt cost 12). Lúc này mới tạo user LOCAL **đã xác minh**,
  gán role `LEARNER` và phát `identity.user.created`. DB chỉ lưu bản băm SHA-256 của token.
- Thời gian chờ 60 giây/email; gửi lại không huỷ link còn hạn. Hoàn tất thì mọi link cùng email bị tiêu thụ.
- Tài khoản LOCAL chưa xác minh tạo trước V21 chỉ được tiếp quản bằng link mới + mật khẩu chủ hộp
  thư chọn, giữ nguyên `userId`. V21 vô hiệu mọi link `VERIFY_EMAIL` cũ.
- Job dọn tài khoản chưa xác minh (chỉ còn tài khoản cũ trước V21) chạy mỗi giờ, giữ tài khoản
  còn link hợp lệ nhưng **tối đa 7 ngày**.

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
  `<verification-url>#token=<token>&purpose=CHANGE_EMAIL`. Mỗi user 1 mail/60 giây với mọi
  địa chỉ: gửi lại cùng địa chỉ thì bỏ qua, đổi sang địa chỉ khác trong 60 giây trả 409.
  Yêu cầu cũ đã dùng hoặc đã mất hiệu lực không tính.
- Đăng nhập, liên kết và gỡ liên kết Google; không tự gộp tài khoản theo email.

### 1.4. Chống brute-force (rate limit)
- Quota theo **IP + nhóm thao tác** (login, register, reset, verify, confirm) và quota tổng
  toàn instance; route alias dùng chung quota. Vượt quota trả HTTP 429 + `Retry-After`.
- IP lấy từ địa chỉ thật của kết nối. Header `X-Forwarded-For`/`Forwarded` chỉ được tin khi
  đến từ proxy nội bộ (`server.forward-headers-strategy: native`).
- Path được decode trước khi so khớp, nên URL percent-encode không vượt được giới hạn.
- **Sai mật khẩu hiện tại** (đổi mật khẩu, username, email, tự vô hiệu hoá, liên kết/gỡ Google):
  tối đa **5 lần sai/15 phút/tài khoản**, quá thì trả 429 `AUTH_RATE_LIMITED` + `Retry-After`
  và không chạy bcrypt (FR-ID17). Bộ đếm theo instance. Mỗi lần thử được **giữ chỗ trước khi
  chạy bcrypt**, nên gửi nhiều request song song cũng không vượt quá 5 lần.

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
- **Become a Tutor** (nhánh `feat/identity-become-tutor`): nhận event
  `profile.tutor.verification.decided` từ Profile trên topic `profile.events.v1`
  ([contract đề xuất](../../contracts/events/profile-service/README.md)).
  - `VERIFIED` → cấp role `TUTOR`, **giữ phiên**; lần refresh token kế tiếp sẽ có `TUTOR`.
  - `REJECTED` → gỡ `TUTOR` và **thu hồi mọi phiên**.
  - Mỗi `eventId` chỉ áp dụng một lần (inbox); event sai định dạng vào `profile.events.v1.DLT`.
    Audit ghi `ROLE_GRANTED:TUTOR`/`ROLE_REVOKED:TUTOR` với người duyệt (`decidedBy`).
  - Bật bằng `IDENTITY_TUTOR_VERIFICATION_ENABLED=true`, cần thêm `KAFKA_ENABLED=true` và
    `INBOX_ENABLED=true` (thiếu thì app dừng khi khởi động).
  - Profile **chưa** phát event này và còn chặn LEARNER nộp hồ sơ tutor (BACKEND_CONTRACT_GAP).

### 1.7. Danh sách 46 API

| Nhóm | API ID | Nội dung |
|---|---|---|
| Xác thực cơ bản | 01–08, 11, 46 | Health, đăng ký (gửi email), hoàn tất đăng ký, xác minh/gửi lại email, login LOCAL/Google, refresh, logout, thông tin người dùng |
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

### 2.0. Đợt 4 — 03/12/2026 (nhánh `feat/identity-email-first`)

| # | Thay đổi | Đóng vấn đề nào |
|---|---|---|
| 1 | Đăng ký bằng email trước (từ `task/fix-identity-service`, ADR 0006): `register` luôn trả 202, mật khẩu đặt sau khi chứng minh hộp thư | Lộ email qua `POST /register`; bấm đăng ký 2 lần nhận mail reset; tài khoản bị xoá sau 7 ngày trước khi bấm link |
| 2 | Gỡ logic "đăng ký lại thì đổi mật khẩu ngẫu nhiên và gửi link reset" của đợt 1–3 | Không còn cần: đăng ký không còn lưu mật khẩu |
| 3 | Throttle sai mật khẩu hiện tại giữ chỗ trước bcrypt (`PasswordProofThrottle`), bỏ `PasswordProofThrottleFilter` | Request song song vượt giới hạn 5 lần/15 phút |

### 2.1. Đợt 3 — 02/12/2026 (review lần 2 và 3, đối chiếu SRS)

| # | Lỗi | Hậu quả trước khi sửa | Sau khi sửa |
|---|---|---|---|
| 1 | Đăng ký lại huỷ mọi token, kể cả link reset vừa gửi | Kẻ tấn công đăng ký lại mỗi 61 giây → link reset của nạn nhân luôn chết | Chỉ huỷ link **xác minh**; link reset giữ nguyên |
| 2 | (Do bản sửa đợt 2 gây ra) đăng ký lại bị bỏ qua khi link còn hạn | Chiếm tài khoản trước: nạn nhân bấm link xác minh cũ → tài khoản được xác minh với mật khẩu của kẻ tấn công | Bỏ cách đó; đăng ký lại luôn huỷ mật khẩu và link xác minh |
| 3 | Đổi email: throttle chỉ áp dụng cho cùng địa chỉ (bản sửa đợt 2) | Người dùng đã đăng nhập gửi mail không giới hạn tới mọi địa chỉ | 1 mail/60 giây/user; địa chỉ khác trong 60 giây trả 409 thay vì báo thành công giả |
| 4 | Job dọn tài khoản giữ tài khoản còn link hợp lệ mãi mãi | Ai cũng xin được link → chiếm giữ email vô thời hạn, chặn chủ email đăng nhập Google | Giới hạn cứng 7 ngày |
| 5 | Không giới hạn số lần sai mật khẩu hiện tại (SRS FR-ID17) | Có access token bị lộ là dò được mật khẩu không giới hạn | 5 lần sai/15 phút/tài khoản, trả 429; giữ chỗ trước bcrypt nên request song song không lọt |
| 6 | Bcrypt chạy khi đang giữ khoá quản trị toàn cục (SRS kế hoạch mục 2) | Một người dùng gọi tự vô hiệu hoá/liên kết Google liên tục làm tắc mọi đăng nhập Google và thao tác admin | Kiểm tra mật khẩu trước khi lấy khoá, kiểm tra lại phiên sau khi lấy khoá |
| 7 | Một dòng mail không giải mã được làm nghẽn hàng đợi (SRS kế hoạch mục 7) | Đổi khoá mã hoá hoặc dữ liệu hỏng → không email nào được gửi đến khi dòng đó hết hạn | Claim và giải mã tách riêng; dòng hỏng bị xoá và ghi log, hàng đợi chạy tiếp |

### 2.2. Đợt 2 — 01/12/2026 (review lần 1)

| # | Lỗi | Sau khi sửa |
|---|---|---|
| 1 | Rate limit tin header `X-Forwarded-For` của client (`forward-headers-strategy: framework`) | Chỉ tin header từ proxy nội bộ (`native`) |
| 2 | Rate limit so khớp path chưa decode (`/api/v1/auth/l%6Fgin` lọt) | So khớp trên path đã decode |
| 3 | Job dọn xoá tài khoản đang có link reset hợp lệ | Giữ tài khoản còn link reset (có giới hạn 7 ngày ở đợt 3) |

Hai bản sửa khác của đợt 2 (throttle đăng ký lại, throttle đổi email theo địa chỉ) đã được thay
thế ở đợt 3 vì gây lỗ hổng mới.

### 2.3. Đợt 1 — 01/12/2026

| Lỗi | Sau khi sửa |
|---|---|
| Đăng ký lại email chưa xác minh giữ mật khẩu người đăng ký trước | Vô hiệu mật khẩu và token cũ; chủ hộp thư đặt mật khẩu qua link reset |
| Request đã bị giới hạn IP vẫn tiêu hao quota chung | Chỉ tăng bộ đếm tổng khi request qua được quota riêng |
| Link đổi email đi vào API xác minh đăng ký | Fragment `purpose=CHANGE_EMAIL`; web gọi API đổi email có xác thực |

### 2.4. Hardening 04/11/2026

Chi tiết ở [ADR 0004](../../docs/adr/0004-identity-security-and-delivery-hardening.md): rate limit
login/register/quên mật khẩu; SMTP gửi bất đồng bộ qua hàng đợi mã hoá; API đọc không khoá; secret
máy dùng `{sha256}` thay BCrypt; bỏ N+1 khi liệt kê user; xác minh Google ngoài transaction; job dọn
token hết hạn; bổ sung unit test use case.

### 2.5. Vấn đề còn mở (chưa sửa)

| Vấn đề | Lý do chưa sửa |
|---|---|
| Sau gateway mọi người dùng chung một IP → chung quota (SRS kế hoạch mục 3, 14) | Gateway xoá header `X-Forwarded-*`; cần sửa gateway hoặc rate limit tập trung |
| Quota tổng toàn instance có thể bị vài chục IP dùng hết, chặn người dùng thật | Đánh đổi có chủ ý trong ADR 0004 (fail closed); cần rate limit phân tán |
| API đổi email trả 409 khi email đã có tài khoản → dò được email | Cần đổi contract API |
| Không phát event khi job dọn xoá user (FR-ID21) | Cần thêm event vào `contracts/events` |
| Gateway và frontend chưa theo contract v2: thiếu route `POST /api/v1/auth/registrations/complete`, form đăng ký còn gửi mật khẩu | BACKEND_CONTRACT_GAP, phải sửa cùng lúc khi merge (ADR 0006) |
| SRS BR-ID06/07/08 mô tả khác code (mật khẩu mới, huỷ mọi token, không có giới hạn 7 ngày) | Đề xuất cập nhật SRS cho khớp code |

---

## 3. Cách thực hiện bản sửa

### 3.1. Chi tiết thay đổi code (đợt 3)

**Đăng ký lại email chưa xác minh** · [AuthenticationUseCase.java](src/main/java/com/tutornet/identity/application/usecase/AuthenticationUseCase.java),
[JdbcIdentityStore.java](src/main/java/com/tutornet/identity/adapter/out/persistence/JdbcIdentityStore.java)

Port mới `IdentityStore.disableUnverifiedCredential(userId, hash, now)`: đổi mật khẩu và chỉ huỷ
token `VERIFY_EMAIL`, **không tăng `auth_version`** nên link reset cũ (gắn với `auth_version`) vẫn hợp lệ.

```java
store.disableUnverifiedCredential(account.userId(), passwords.encode(tokens.opaque()), clock.instant());
account = store.lockUser(account.userId()).orElseThrow();
if (!store.actionRecentlySent(account.userId(), "RESET_PASSWORD", clock.instant().minusSeconds(60)))
    sendAction(account, "RESET_PASSWORD", resetTtl);
```

**Giới hạn sai mật khẩu hiện tại** · [PasswordProofThrottle.java](src/main/java/com/tutornet/identity/application/usecase/PasswordProofThrottle.java)

Lớp mới trong `application.usecase`, một bean dùng chung cho `AccountUseCase` và
`IdentityLifecycleUseCase`. `verify(userId, hash, password, hasher)` kiểm tra quota trước (đã đủ 5 lần
sai trong 15 phút thì ném `AuthFailure(RATE_LIMITED, retryAfter)`, không chạy bcrypt), sau đó so mật
khẩu; đúng thì xoá bộ đếm, sai thì ghi nhận. Mọi chỗ kiểm tra mật khẩu hiện tại đều đi qua đây.
`AuthFailure.Code.RATE_LIMITED` được [AuthExceptionHandler.java](src/main/java/com/tutornet/identity/adapter/in/web/auth/AuthExceptionHandler.java)
trả về 429 `AUTH_RATE_LIMITED` kèm `Retry-After`, đúng mã lỗi trong SRS.

**Bcrypt ngoài khoá quản trị** · `AccountUseCase.disableSelf`, `IdentityLifecycleUseCase.completeGoogleLink`, `unlinkGoogle`

Thứ tự mới: đọc user không khoá → kiểm tra mật khẩu → `lockAdministration()` → khoá user và kiểm tra
lại phiên. Nếu mật khẩu bị đổi giữa chừng thì phiên bị thu hồi, bước kiểm tra lại sẽ từ chối.

**Đổi email** · [IdentityLifecycleUseCase.java](src/main/java/com/tutornet/identity/application/usecase/IdentityLifecycleUseCase.java)

Trong `sendEmail()`: yêu cầu trước còn hiệu lực (chưa dùng, đúng `auth_version`) và tạo trong 60 giây
→ cùng địa chỉ thì bỏ qua, khác địa chỉ thì `AccountFailure(STATE_CONFLICT)`.

**Job dọn tài khoản** · [UnverifiedAccountCleanupJob.java](src/main/java/com/tutornet/identity/adapter/in/scheduling/UnverifiedAccountCleanupJob.java)

Điều kiện "còn link hợp lệ" chỉ áp dụng khi tài khoản chưa quá `MAX_UNVERIFIED_AGE` (7 ngày, hoặc
bằng `verification-ttl` nếu TTL dài hơn).

**Hàng đợi mail** · [JdbcIdentityMailQueue.java](src/main/java/com/tutornet/identity/adapter/out/persistence/JdbcIdentityMailQueue.java)

`claim()` commit việc claim trước rồi mới giải mã. Giải mã lỗi thì xoá đúng dòng đó (theo `id` và
`claim_id`), ghi log cảnh báo (không ghi nội dung) và claim dòng tiếp theo, tối đa 50 dòng mỗi lần.

**Đợt 2 còn giữ:** `forward-headers-strategy: native` trong [application.yml](src/main/resources/application.yml);
filter rate limit lấy path qua `UrlPathHelper.getPathWithinApplication` trong
[AuthenticationRateLimitFilter.java](src/main/java/com/tutornet/identity/adapter/in/web/auth/AuthenticationRateLimitFilter.java).

### 3.2. Test hồi quy

| Test | Kiểm tra |
|---|---|
| `AuthenticationFlowIT.registeringUnverifiedEmailReclaimsItFromSquatter`, `reclaimingUnverifiedEmailRequiresMailboxProofBeforeSettingPassword` | Link xác minh của người đăng ký trước không dùng được sau khi đăng ký lại |
| `AuthenticationFlowIT.repeatedRegistrationKeepsResetLinkUsable` | Đăng ký lại nhiều lần, link reset cũ vẫn đặt được mật khẩu |
| `AuthenticationProvisioningEventTest.repeatedRegistrationOfUnverifiedEmailIsThrottled` | Trong 60 giây vẫn huỷ link xác minh nhưng không gửi thêm mail |
| `IdentityLifecycleUseCaseTest.emailChangeIsThrottledPerUserWhateverTheTarget` | Địa chỉ khác trong 60 giây trả 409; cùng địa chỉ bị bỏ qua |
| `AuthenticationFlowIT.cleanupIgnoresLiveLinksOnceAccountExceedsMaximumAge` | Tài khoản quá 7 ngày bị xoá dù còn link reset |
| `PasswordProofThrottleTest` | 5 lần sai → 429, không chạy bcrypt; đúng mật khẩu xoá bộ đếm; hết 15 phút mở lại |
| `AuthenticationFlowIT.wrongCurrentPasswordIsThrottledPerAccount` | Qua HTTP: 5 lần 401 rồi 429 kèm `Retry-After` và `AUTH_RATE_LIMITED` |
| `AuthenticationFlowIT.undecodableMailDoesNotBlockTheQueue` | Dòng mail hỏng đứng đầu hàng đợi bị xoá, mail xác minh vẫn tới |
| `AuthenticationRateLimitFilterTest.percentEncodedPathIsStillRateLimited` | `/api/v1/auth/l%6Fgin` vẫn bị giới hạn |

Việc chuyển bcrypt ra ngoài khoá quản trị không có test riêng về thời gian giữ khoá; các test luồng
tự vô hiệu hoá và liên kết Google hiện có vẫn đạt.

### 3.3. Kết quả kiểm chứng

| Hạng mục | Kết quả (02/12/2026) |
|---|---|
| Unit và architecture tests | **248 tests đạt**, 0 lỗi, 0 bỏ qua |
| Integration tests (Testcontainers PostgreSQL/Kafka) | **67 tests đạt** |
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
