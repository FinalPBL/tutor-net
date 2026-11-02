# Kết quả kiểm chứng Profile Service theo TutorNET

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
- Xác minh, upload, file private, MinIO lỗi, cleanup rollback và orphan cleanup.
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


## 03/10/2026 ? Rebased security follow-up

`spotless:apply clean verify`: 162 unit/architecture + 32 integration tests;
0 failures/errors/skips. Integration now uses real MinIO and restricted credentials.
Local bootstrap/replay and actionlint passed. Strict image gates correctly fail:
Profile OS 8 HIGH (JAR 0 HIGH/CRITICAL); MinIO 2 CRITICAL/4 HIGH.
No waiver, no production deploy, no GitHub CI rerun. See
[security follow-up](../security/security-review-2026-10-03.md).

## Runtime follow-up - 2026-10-03

After rebase onto dev `870c85c`, the final `spotless:apply clean verify` run
succeeded: 162 unit/application/architecture + 34 integration tests, with zero
failures/errors/skips. Coverage checks passed. The two added integration tests
exercise the packaged Java image: PNG/JPEG/PDF validation, non-root execution,
PostgreSQL/Kafka startup, health 200 and unauthenticated /me 401.

The final Profile image now uses digest-pinned Temurin Java 21 on Alpine. Trivy
0.74.0 without ignores/unfixed filtering exited 0: OS and Java each have zero
HIGH/CRITICAL findings. This supersedes the earlier Profile 8 HIGH result above.
MinIO's earlier 2 CRITICAL/4 HIGH remain unresolved; full CI is not claimed PASS.
No production deployment or Postman run occurred in this follow-up.

See [runtime scan and test evidence](../security/profile-runtime-2026-10-03.md).


## CI repair after dev cleanup - 2026-11-02

The first post-merge runs failed:
- [Security dependency scan](https://github.com/FinalPBL/tutor-net/actions/runs/41437794606/job/125251847786).
- [MinIO image scan](https://github.com/FinalPBL/tutor-net/actions/runs/41437794604/job/125251901745).
- [Profile verify](https://github.com/FinalPBL/tutor-net/actions/runs/41437794604/job/125251901865).

Root causes and changes:
- `ProfileApiIT` and local Compose referenced the Kubernetes MinIO ConfigMap
  deleted by dev. Both now use `config/minio/profile-policy.json` within the service;
  the policy is identical to the former ConfigMap JSON, without wider permissions.
- Dependency management pins `at.yawk.lz4:lz4-java` 1.11.4,
  `com.google.guava:guava` 33.7.2-jre and `org.xerial.snappy:snappy-java` 1.1.10.9.
- MinIO/MC rebuild with Go 1.26.10, compress 1.18.7, go-jose 4.1.6 where used,
  x/net 0.60.0, x/crypto 0.57.0 and x/text 0.42.0. Source releases stay unchanged.
- An extra runtime scan found Brotli CVE-2026-111497 and Expat CVE-2026-77214
  in the old Profile base. The replacement is digest-pinned Temurin 21.0.13+9
  on Alpine 3.24, retaining UID/GID 65532 and headless operation.

Executed locally on 2026-11-02:

| Check | Actual result |
| --- | --- |
| `mvnw.cmd -B -ntp clean verify` | PASS: 162 unit/application/architecture + 34 integration; 0 failures/errors/skips |
| Spotless and JaCoCo gates | PASS; coverage threshold unchanged |
| Real MinIO file/private-bucket/credential/cleanup tests | PASS as part of ProfileApiIT |
| Packaged runtime image tests | PASS: image validation and PostgreSQL/Kafka startup, non-root and unauthenticated API 401 |
| Compose config and unchanged policy JSON | PASS |
| Trivy 0.74.0 Profile SBOM, empty ignore, unfixed included | PASS: 0 HIGH/CRITICAL |
| Trivy 0.74.0 full Profile image, empty ignore, unfixed included | PASS: 0 HIGH/CRITICAL |
| MinIO gate, empty ignore, existing ignore-unfixed policy | PASS: 0 blocking findings |
| MinIO unfiltered HIGH/CRITICAL report | 2 CRITICAL + 4 HIGH remain in upstream MinIO, no fixed version reported |

Local evidence is under the review worktree `.local/ci-73bec13/` and is not
committed. GitHub's earlier failing run is not overwritten by these local results;
new workflow runs must verify the subsequent commit. No production deployment,
PR merge or risk-policy change was performed. Postman was not rerun in this repair.
