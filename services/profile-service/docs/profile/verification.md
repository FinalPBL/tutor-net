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
