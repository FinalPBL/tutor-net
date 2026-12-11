# Kết quả kiểm chứng Profile Service theo TutorNET

> **Cập nhật bảo mật (2026-11-04):** Kết quả hiện tại nằm ở phần ngay dưới và trong
> [platform-conformance.md](platform-conformance.md#f-verification-ledger).
> Lần chuyển đổi ngày 2026-09-22 được giữ riêng làm bằng chứng lịch sử.

## Historical dependency security remediation — 2026-11-04

Executed `.\mvnw.cmd -B -ntp clean verify` using Microsoft OpenJDK **21.0.12**,
from **16:24:51 to 16:28:01 +07:00** on **2026-11-04**: **BUILD SUCCESS, exit 0**.

| Check | Fresh evidence |
|---|---|
| Surefire | 40 suites, **214 tests**, 0 failures/errors/skips |
| Failsafe | 2 suites, **31 tests**, 0 failures/errors/skips: 6 DatabaseMigrationIT + 25 ProfileApiIT |
| Docker integration | Docker Desktop 29.9.2: PostgreSQL 18/17, Kafka 4.1.0 and S3Mock; real Flyway, provisioning/retry/DLT, object-storage and transaction cases executed |
| JaCoCo | **87.81% instruction**, 89.22% line, 68.90% branch; unchanged 60% instruction threshold passed |
| Spotless / architecture | **219 Java files clean**; all 10 architecture checks passed |
| Production JAR / CycloneDX 1.6 SBOM | Both contain LZ4 **1.11.4**, Guava **33.7.2-jre**, Snappy **1.1.10.9**; prior versions absent; SBOM has 216 components |
| Java 21 compatibility probe | Native LZ4/Snappy round trips, Guava usage, excessive Snappy declared-length rejection and unaligned typed-array rejection passed |
| Runtime output | **3,047 JSON records** parsed with no malformed records or duplicate fields; ERROR output traced to intentional negative tests; no unexpected startup/appender failure |

Historical dependency snapshot: Spring Boot **4.1.1**, Spring Kafka **4.1.1**, Kafka
Clients **4.2.1** and MinIO **8.6.0** were unchanged. The version check failed on exactly the three vulnerable
artifacts before the change and passed on the rebuilt JAR/SBOM. Raw output and
probes remain ignored under `.local/`; actual test XML is under `target/`.

This patches the dependency versions associated with the four reported HIGH
findings; it does **not** establish security closure. The separate root CI task
must fix Trivy image-scan installation, enforce dependency findings, and establish
Profile CodeQL extraction/reporting and the required GitHub Code Security settings.
No root workflow was modified, and shared environment connection files were not
read or changed by this dependency-remediation task. Cache remains disabled pending PEX-02.

## Historical conversion verification — 2026-09-22

Ngày chạy: **2026-09-22**. Đích: `tutor-net/services/profile-service`. Kết quả dưới đây được chạy thực tế trên bản chuyển đổi; không sử dụng lại PASS của v2.

| Kiểm tra | Kết quả thực tế | Bằng chứng local |
|---|---|---|
| Maven `clean verify` | **PASS**, BUILD SUCCESS lúc 10:23:18 +07:00 | `verify-template.log` |
| Unit và kiến trúc | **162 test**, 0 failure, 0 error, 0 skipped; gồm 10 kiểm tra kiến trúc | `target/surefire-reports/` |
| Integration | **31 test**, 0 failure, 0 error, 0 skipped: 6 migration + 25 ProfileApiIT | `target/failsafe-reports/` |
| JaCoCo instruction | **87.45%**, ngưỡng giữ nguyên 60% | `target/site/jacoco/index.html` |
| Spotless, Enforcer, SBOM | **PASS** trong verify | `target/bom.json`, `verify-template.log` |
| Docker app | Build từ JAR vừa verify, health `UP` tại `http://localhost:8083` | `.local/compose-app.log` |
| Postman collection qua Newman | **51 request, 97 assertion, 0 failure** | `.local/postman-results.json` |
| Kafka → projection | **PASS**, đọc current projection bằng service JWT | `.local/projection-check.json` |
| Restart + replay provision | **PASS**, response hồ sơ không đổi; 4 profile / 27 outbox event trước và sau | `.local/restart-check.json` |

## Phạm vi đã kiểm tra

- So sánh 9 bảng nghiệp vụ với database tham chiếu tạo trực tiếp từ SQL v2: cột, nullable, constraint, index và comment. Database mới có thêm platform_outbox_event và flyway_schema_history, tổng 11 bảng mặc định.
- 41 thao tác Profile/health khớp tài liệu OpenAPI; quyền ADMIN/TUTOR/LEARNER, token sai/hết hạn, disabled và Identity timeout.
- PATCH gộp rollback; hồ sơ công khai/ẩn theo dữ liệu; ownership bản ghi con; học vấn, kinh nghiệm, khu vực dạy và học phí.
- JPA round-trip, giữ ID/timestamp của dữ liệu không đổi, khóa cập nhật và provision đồng thời.
- Xác minh, upload, file private, historical MinIO-error behavior, cleanup rollback và orphan cleanup.
- Upload chứng chỉ vượt dung lượng trả 413 ProblemDetail, có code FILE_TOO_LARGE và requestId.
- Outbox transaction/rollback/retry; event trùng; consumer retry/DLT; gửi DLT thất bại không được coi là recovered.
- Domain không phụ thuộc framework; application không phụ thuộc adapter; inbound adapter không inject outbound port trực tiếp.

## Các lỗi đã phát hiện và sửa khi chuyển đổi

1. Cấu hình Jackson 2 không tương thích Jackson 3 của Spring Boot 4; mapper platform cần Spring builder để serialize extension ProblemDetail đúng cấp gốc.
2. Thiếu starter RestClient/Kafka cho auto-configuration của Boot 4.
3. Constructor injection/binding của ClientLogIngestionService, ApiProblemFactory và IdempotencyProperties cần chỉ rõ; test context bảo mật bổ sung Clock thật.
4. Tomcat đóng kết nối khi bỏ phần upload dư; cấu hình drain có giới hạn 12 MB giúp client nhận đầy đủ 413 trong bài kiểm thử 11 MB. Giới hạn avatar 5 MB, chứng chỉ 10 MB.
5. Docker context cần cho phép JAR, loại fixture/token/khóa local; thư mục log phải ghi được bởi user 10001.

Các sửa platform chỉ nằm trong bản sao service; golden template giữ nguyên.

## Tái hiện

Theo [README](../../README.md), chạy fixture, Compose và `./mvnw.cmd -B -ntp clean verify`. Sau khi app chạy, seed location và publish fixture; chạy Postman collection với environment private vừa tạo. Dùng `scripts/check-projection.ps1` và `scripts/verify-restart.ps1` cho hai bài cuối (restart yêu cầu app chạy qua Compose).

Report `.local` có thể chứa token/request đầy đủ và không được commit. Token local có hạn 1 giờ; tạo lại trước khi chạy nếu đã hết hạn. Kết quả đếm 4/27 thuộc lần chạy này, không phải số lượng bắt buộc cho mọi lần chạy collection.

## Giới hạn

Identity là WireMock; Search là phía đọc projection giả lập, chưa tích hợp dịch vụ thật. Không có bước chuyển dữ liệu database v2, triển khai production hoặc chính sách vận hành tự động cho outbox DEAD. Dữ liệu và source v2 giữ riêng. Chưa commit/push thay đổi.

## Become a Tutor

- A registered and verified Learner can create a private Tutor draft with the tutor
  section of PATCH /api/v1/profiles/me. The current request requires experience
  years and teaching mode to create the extension. A valid name is required to
  submit. Experiences, certificates, rates and teaching areas use the existing
  owner endpoints. Subject and grade declarations remain owned by Skill.
- POST /api/v1/profiles/me/tutor/verification-requests moves DRAFT or REJECTED to
  PENDING. The owner reads progress at tutor.verificationStatus in GET
  /api/v1/profiles/me. A submitted application cannot be edited through the
  Tutor draft endpoints during review.
- ADMIN lists pending requests using GET /api/v1/admin/profiles?status=PENDING.
  POST /api/v1/admin/tutors/{userId}/verification decides a PENDING application.
  Profile writes the final status and the decision event in one transaction.
- An application is eligible for public Tutor views when VERIFIED, the target
  has the TUTOR role in Identity, and the public profile fields are complete.
  Existing Tutor profiles retain their legacy visibility and verification behavior.
