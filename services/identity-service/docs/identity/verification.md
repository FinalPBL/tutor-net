# Kiểm chứng hardening Identity — 04/11/2026

`./mvnw -U -B -ntp clean verify`: **BUILD SUCCESS**, kết thúc 20:30:06 +07:00,
75 giây. **218 unit/architecture + 48 integration tests**, 0 failures/errors/skipped.
Spotless, ArchUnit và JaCoCo gate đạt; instruction coverage **91,69%**
(12.619/13.762). Không hạ threshold hoặc bỏ test.

Chạy trên bản sao cô lập `/tmp/identity-hardening-verify.QstHkS` để tránh nhiễu
class build trong workspace. Source/resources/tests đã được đối chiếu giống hoàn toàn
với `services/identity-service/src` sau gate. Không dùng báo cáo test cũ để cộng số.
Báo cáo XML/JaCoCo trong `target/` của bản sao; log `/tmp/identity-verify-isolated.log`.
Các đường dẫn /tmp là bằng chứng phiên làm việc, không phải artifact lưu trữ lâu dài.

## Hành vi đã kiểm chứng

- Quota theo IP/scope, alias chia sẻ quota, bỏ qua X-Forwarded-For do client gửi,
  429/Retry-After, hết window phục hồi, giới hạn dung lượng fail closed.
- Các API đọc vẫn trả kết quả khi transaction khác giữ khóa user/advisory; session
  revoked và thiếu permission vẫn bị từ chối. Các test cạnh tranh admin cuối cùng giữ nguyên.
- Permission grant/revoke áp dụng với chính JWT cũ; không phải đăng nhập lại.
- Reset token hợp lệ xác minh email, từ chối mật khẩu yếu, token tái sử dụng và mật khẩu cũ.
- Google verifier chạy ngoài transaction; mutation chỉ xảy ra sau proof hợp lệ.
- Token cleanup giữ consumed refresh chưa hết hạn; replay vẫn thu hồi cả family;
  token hết hạn được xóa.
- Email enqueue rollback cùng nghiệp vụ; ciphertext không chứa recipient/token plaintext;
  AES-GCM chống sửa payload/đổi row ID; lease hết hạn cho claim lại, ack cũ không xóa claim mới.
- SMTP transport được gọi ngoài transaction. SMTP lỗi giữ account/action, queue retry;
  sau khi transport phục hồi, email dùng được để xác minh/đăng nhập.
- Internal access-context dùng machine-secret SHA-256 qua Basic HTTP thật trong IT;
  sai secret/bearer bị từ chối. BCrypt người dùng và các test chữ ký JWT giữ nguyên.
- Script `prepare-local.py --upgrade-hardening` chạy trên fixture tạm: giữ secret/DB password,
  giữ khóa mail sau chạy lại, key đủ 32 byte, file mode 0600. Không sửa runtime.env thật.

Integration dùng PostgreSQL thật qua Testcontainers, HTTP app thật, SMTP transport
fixture và Google test keys; SMTP socket adapter có unit test riêng. Không tuyên bố
đã gửi thư ngoài hệ thống hay dùng tài khoản Google thật. Không chạy lại live smoke
42 API, load test, frontend/Profile E2E hoặc deployment production.

OpenAPI 1.3.0 và collection Postman 45 request parse được; cập nhật mô tả và
assertion cho 429/Retry-After. Chưa chạy collection HTTP trong lượt này. CLI Postman
hiện cài không hỗ trợ `postman status` (unknown command); không xác nhận trạng thái
workspace/cloud hoặc thay cấu hình kết nối.

## Sự cố đã xử lý trong lượt chạy

Lượt đầu trong workspace gặp lỗi discovery class; build bản sao cô lập tránh nhiễu
output. Lượt integration đầu phát hiện PostgreSQL suy luận tham số phép cộng interval
sai kiểu; đã ép `timestamptz` và chạy lại **toàn bộ** gate đạt.
Logback vẫn có cảnh báo/lỗi ghi trùng `requestId` đã ghi nhận từ trước; không thuộc
thay đổi nghiệp vụ này và không ảnh hưởng kết quả assertions.

---

# Lịch sử trước hardening (không thay thế kết quả 04/11)

## Kiểm chứng lịch sử — 2026-10-27, sau migration V16/V17

## Kết quả kiểm tra lại

- `./mvnw -U -B -ntp clean verify`: BUILD SUCCESS; **207 unit/architecture + 42
  integration tests**, 0 failures/errors/skipped. Spotless, ArchUnit, JaCoCo đạt.
- Khởi động lại JAR vừa build trên PostgreSQL local schema V17 và SMTP Mailpit.
- `python3 scripts/smoke-remaining-local.py`: **42 API, 73 HTTP checks đạt**.
  Report runtime: `.local/smoke-remaining-report.json`; log `.local/api-review-smoke.log`.
- Google 06/19/20 chỉ kiểm chứng bằng test key trong integration tests; không
  tính là smoke với Google thật. Không có tuyên bố 45/45 live provider verification.

## Ảnh hưởng của thay đổi DB

Không phát hiện hồi quy trong các kịch bản đã chạy. HTTP method/path và JSON
không bị thay đổi bởi V16/V17. Các SQL writer đã đổi assigned_at sang granted_at,
ghi timestamp NOT NULL, cập nhật last_login_at và dùng advisory lock thay guard table.

| Phần ảnh hưởng | Bằng chứng |
|---|---|
| Đăng ký/verify/login | HTTP smoke; integration test timestamp, BCrypt/hash, yêu cầu verified |
| Username/đổi email | HTTP smoke và test cạnh tranh/token/ownership |
| Refresh/logout/đổi-reset mật khẩu | HTTP smoke và integration replay/parallel refresh/invalidation |
| Role/permission | HTTP smoke grant/revoke và kiểm tra authorization |
| Bảo vệ admin cuối cùng | Integration test cạnh tranh giữ nguyên |
| Migration | Nâng V15 có dữ liệu lên V17; so sánh cột chín bảng theo reference; giữ metadata bốn bảng và dữ liệu refresh |
| Outbox | Kiểm tra schema tạo được; chưa có publisher/enqueue nghiệp vụ để kiểm tra delivery |

App cũ không tương thích schema mới (granted_at và guard table đã thay đổi);
cần dừng bản cũ trước khi khởi động bản mới. Bằng chứng này không xác nhận các
writer ngoài service hoặc consumer chưa được kiểm thử.

## Sự cố trong lượt kiểm tra

Lần smoke đầu gặp 503 MAIL_UNAVAILABLE tại register trong lúc build clean diễn
ra trên đường dẫn JAR của ứng dụng đang chạy. Mailpit healthy, SMTP NOOP trả 250.
Sau khi build hoàn tất và khởi động lại JAR, toàn bộ 73 HTTP checks đạt.
Chưa có bằng chứng exception SMTP gốc để khẳng định nguyên nhân chính xác; không
quy kết đây là lỗi migration. Runbook/README hướng dẫn dừng app trước khi clean/build.

## Giới hạn

Chưa kiểm chứng Google thật, SMTP bên ngoài, frontend, E2E Identity–Profile,
production, load test hoặc Docker image/Trivy mới. Không chạy kiểm thử gửi email
thật; Mailpit là SMTP sink local. Report và credential chứa dữ liệu thử chỉ lưu
.local. Không dùng số lượt HTTP checks để tuyên bố bao phủ mọi nhánh lỗi.

---

## Lịch sử kiểm chứng (không thay thế kết quả hiện hành)

# Kiểm chứng Identity: 45 API trong code

- `./mvnw -B -ntp spotless:apply clean verify`: **BUILD SUCCESS**, 207 unit/architecture
  tests và 40 integration tests, 0 failure/error/skipped. Spotless, ArchUnit, JaCoCo đạt.
- `python3 scripts/smoke-remaining-local.py`: **42 API, 73 HTTP checks** trên jar
  local thật, PostgreSQL và Mailpit. Report `.local/smoke-remaining-report.json`.
- Google API-06/19/20: kiểm thử HTTP với ID token RS256 ký bằng test key, qua
  verifier thật với public key test. Không mock kết quả xác minh chữ ký. Sai chữ ký,
  issuer/audience, hết hạn, email chưa xác minh và thiếu Client ID có test từ chối.
  **Chưa xác minh Google thật**, không ghi nhận 45/45 smoke với provider thật.
- Kiểm thử mới bao phủ ownership phiên, giữ phiên hiện tại, disable/enable,
  last-admin, permission grant/revoke và session invalidation, username cạnh tranh,
  email token hết hạn/thay thế/khác owner, rollback SMTP, Google-only và chống merge
  theo email. Bộ test cũ vẫn chạy.
- Outbox/provision Profile, E2E hai service, rate limiting/key rotation production
  không được bổ sung hoặc xác nhận trong đợt này. Không build/scan lại Docker image;
  bằng chứng image bên dưới thuộc phiên bản trước.

## Bằng chứng các đợt trước (không đại diện bản 45 API)

# Kiểm chứng 24 API Identity — 19/10/2026

## Bổ sung Swagger local

- Bật tài liệu bằng profile `local-docs` trong `scripts/run-local.sh`.
- Gate sau bổ sung: 205 unit/architecture + 32 integration tests đạt, không
  failure/error/skipped. Hai test mới kiểm tra tài liệu tắt mặc định và Swagger
  local khai báo JWT/Basic đúng, không mở quyền truy cập API được bảo vệ.
- HTTP local: Swagger UI, JavaScript và OpenAPI trả 200; health UP;
  `/api/v1/users/me` không có token trả 401.
- Phần này không bổ sung kết quả smoke 24 API hay end-to-end Identity–Profile.

## Bằng chứng trước khi bổ sung Swagger

Lệnh đã chạy trong workspace gốc: `./mvnw -B -ntp spotless:apply clean verify`.

| Thành phần | Unit/architecture | Integration | Kết quả |
| --- | --- | --- | --- |
| Identity | 205 | 30 (19 AuthenticationFlowIT, 6 migration, 4 persistence, 1 runtime) | BUILD SUCCESS; 0 failure/error/skipped |
| Profile (workspace local, ngoài nhánh phát hành Identity) | 170 | 35 | BUILD SUCCESS; 0 failure/error/skipped |

Identity gate kết thúc 11:05:13 +07:00; Profile 11:02:49 +07:00.
Spotless, ArchUnit và JaCoCo threshold đều đạt. Kết quả XML được đối chiếu lại;
jar mới hơn source/test tương ứng. Các chỉnh sửa tài liệu/script sau gate không
được tính là đã chạy trong gate này.

Smoke Identity thật lúc **11:08:40 +07:00**: **24/24 ID đã chọn, 47 HTTP checks**.
Đã đối chiếu `.local/smoke-report.json` với script `scripts/smoke-local.py`.
Có PostgreSQL riêng, SMTP Mailpit, JWT thật; gồm thu hồi phiên, đổi/reset mật khẩu,
admin/RBAC, last-admin, Basic access-context và các trường hợp bị từ chối.
Report runtime/credential chỉ giữ local, không commit. Xem [runbook](local-runtime.md).

**Chưa xác minh xong:** HTTP Identity–Profile hai service thật. Script đã chuẩn bị,
nhưng lần chạy tiếp tục gặp connection refused tại Identity health, chưa tới bước
JWT/access-context. Không báo integration end-to-end đạt. Provision event vẫn là
fixture dự kiến cho test, Identity chưa phát provision tự động. Không kiểm thử
production, SMTP ngoài hệ thống, Gateway/frontend, tải hoặc security audit.

## Gate trước khi phát hành lên feat/identity-service

Chạy lại `./mvnw -B -ntp clean verify` trên checkout riêng của nhánh đích,
kết thúc **19/10/2026 23:37:30 +07:00**: BUILD SUCCESS, 205 unit/architecture
và 30 integration tests; 0 failures/errors/skipped. CI được cập nhật để kiểm tra
4 suite Failsafe hiện tại qua Testcontainers thay vì tên suite cũ đã thay thế.
OpenAPI parse được, local refs hợp lệ và 24 method/path trong api-identify.md khớp.

Vấn đề còn tồn tại: Logback đôi lúc báo `requestId` bị ghi trùng trong quá trình
test, làm một số log không ghi được; build vẫn đạt. Chưa sửa trong đợt phát hành
này. Tích hợp HTTP hai service thật vẫn chưa đạt bằng chứng hoàn tất như ghi trên.
Không đưa hai file API hậu tố local, runtime.env, private key hay credential vào Git.

## Bằng chứng lịch sử trước đợt 24 API

# Phase 4–6 verification

Executed 2026-10-13 in `tutor-net/services/identity-service/`:

```bash
./mvnw -B -ntp clean verify
```

Result: **BUILD SUCCESS**, 52.218 seconds. Local runtime OpenJDK 25;
Maven compiled source/test classes with `--release 21`.

| Gate | Result |
| --- | --- |
| Surefire unit/architecture tests | 205 executed, 0 failures, 0 errors, 0 skipped |
| Failsafe integration tests | 24 executed, 0 failures, 0 errors, 0 skipped |
| AuthenticationFlowIT | 13 real PostgreSQL + HTTP/concurrency tests |
| SMTP transport | Local socket SMTP test, verification/reset messages delivered to test sink |
| Spotless | Passed |
| ArchUnit | 9 rules passed, unchanged |
| JaCoCo instruction coverage | 7,401 covered / 8,354 total = 88.59%; minimum remains 60% |
| CycloneDX | SBOM generated |
| OpenAPI document | YAML parsed; 10 paths; all local references resolve |
| Local key script | `bash -n` passed |

Authentication integration uses PostgreSQL 17 in Testcontainers. Inherited platform
migration/runtime tests use PostgreSQL 18 as specified by their existing fixtures.
Tokens/signatures are real; mail delivery in the HTTP tests is captured through the
mail port. A separate SMTP test exercises JavaMail against an actual local socket
server. No external mailbox is contacted.

Covered authentication behaviors include verification-required login, password
policy, duplicate registration rollback, SMTP failure rollback, no account disclosure
in request responses, resend cooldown/replacement, expiry/purpose/single-use checks,
parallel confirmation, refresh rotation/parallel replay, family revocation persistence,
absolute refresh expiry, logout, reset invalidation, inactive accounts, wrong JWT
issuer/audience/signature/type/missing claims, and public-only JWKS.

Reports: `target/surefire-reports/`, `target/failsafe-reports/`,
`target/site/jacoco/`, `target/classes/META-INF/sbom/`.

Not executed: production deployment, external SMTP delivery, frontend screens,
Profile/Gateway integration, standalone database data migration, load testing or a
production security audit. Phase 7/8 remain as described in the service README.

## Sửa CI Docker/Trivy — 20/10/2026

- Thay Dockerfile placeholder bằng runtime Java 21 distroless non-root; cho phép
  jar đã build qua .dockerignore, loại .local và private key khỏi build context.
- Cập nhật LZ4 1.11.4 cho Identity/Profile. Identity dùng Tomcat 11.0.25,
  Jackson 2 BOM 2.21.7 và Jackson 3 BOM 3.1.7 như Profile đã dùng.
- MinIO build với Go 1.26.9, x/net 0.60.0, crypto 0.57.0, text 0.42.0.
- Clean verify trên checkout đã đồng bộ dev: Identity 205 + 30 tests;
  Profile 162 + 31 tests; không failures/errors/skipped. Profile ở đây là bản
  trên Git, không gồm các thay đổi integration chưa commit ở workspace gốc.
- Cả ba ảnh Docker build thành công. MinIO server/client chạy --version đạt;
  Identity runtime Java 21, user 65532.
- Trivy 0.70.0 local trên cả ba ảnh trả exit 0 với HIGH/CRITICAL,
  ignore-unfixed và .trivyignore sẵn có như CI. Không thêm exception hay tắt gate.
  Đây không phải tuyên bố không có mọi lỗ hổng ở mọi mức độ.
- Kết quả này không bổ sung bằng chứng end-to-end Identity–Profile hoặc production.

## 2026-12-01 — registration recovery, rate limits and email-change links

- `SPRING_PROFILES_ACTIVE=test ./mvnw -U -B -ntp clean verify`: PASS on an isolated
  copy with source identical to the workspace; 243 unit/architecture tests and 63
  integration tests, zero failures/errors/skips; Spotless and JaCoCo gates passed.
- The test profile is required for the Kafka test container's PLAINTEXT listener.
  Running without it fails production Kafka startup validation; production security is unchanged.
- Frontend: `npm test -- --reporter=dot`: 807 passed, 11 existing skips;
  `npm run build` and `npm run lint`: PASS.
- Regressions cover mailbox-proven recovery without retaining either registrant's
  password, rejected requests preserving shared quota, email-change link purpose,
  authenticated endpoint routing, guest instructions and clearing revoked local tokens.
- No live deployment or browser end-to-end SMTP flow was exercised in this run.
