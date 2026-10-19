# Kiểm chứng 24 API Identity — 19/10/2026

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
