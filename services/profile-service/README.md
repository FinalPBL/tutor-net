# TutorNET Profile Service

Bản chuyển đổi từ Profile-Service v2 sang template TutorNET. Code ở service này; bản v2 và database cũ được giữ riêng. Identity là WireMock local, hợp đồng liên dịch vụ chưa phải tích hợp production.

## Technology Stack

Java 21, Spring Boot 4.1.1, Maven Wrapper của template, Spring MVC/Security, JPA + Flyway, PostgreSQL 17, Kafka 4.1.0, WireMock 3.13.1, MinIO build t? Dockerfile infrastructure/images/minio tr?n dev. ArchUnit, Testcontainers, Spotless và JaCoCo 60% giữ chuẩn template.

## Project Structure

- domain: Profile, Certificate, Values và invariant Java thuần.
- application/port/in và usecase: hợp đồng đầu vào, transaction, điều phối nghiệp vụ.
- application/port/out: persistence, Identity, file, sự kiện.
- adapter/in/web và messaging: HTTP/Kafka đầu vào.
- adapter/out/persistence, http, storage, messaging: JPA/projection, Identity, MinIO, outbox adapter.
- platform: nền tảng kế thừa; dùng ProblemDetail, request context, ID, Clock và outbox.
- infrastructure: wiring kỹ thuật riêng của service.

Chi tiết chuyển đổi và các breaking change: [conversion.md](docs/profile/conversion.md).

## Run Local (PowerShell)

Chạy trong services/profile-service, cần JDK 21 và Docker Desktop Linux containers:

```powershell
java scripts/LocalFixtures.java
docker compose up -d --build --wait
docker build -f ../../infrastructure/images/minio/Dockerfile -t tutor-net/minio:security-review ../../infrastructure/images/minio
.\mvnw.cmd -B -ntp clean verify
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

Terminal thứ hai:

```powershell
.\scripts\seed-locations.ps1
.\scripts\publish-fixtures.ps1
```

Hoặc dùng JAR đã verify để chạy app bằng Docker thay cho spring-boot:run:

```powershell
docker compose --profile app up -d --build --wait
```

Nếu Windows chặn script local đã đọc/kiểm tra, chạy qua powershell -NoProfile -ExecutionPolicy Bypass -File scripts/seed-locations.ps1 (tương tự publish-fixtures).

| Thành phần | Local |
|---|---|
| API | http://localhost:8083 |
| PostgreSQL | localhost:55434 / profile_template |
| Kafka | localhost:59094 |
| Identity mock | http://localhost:58083 |
| MinIO S3 / console | http://localhost:59100 / http://localhost:59101 |

Flyway tạo database schema mới; không dùng SQL init của v2. Compose có volume riêng, không xóa volume khi thử lại. Không dùng credential local cho production.

## Postman

Import postman/profile-service.postman_collection.json và .local/postman.local.private.json; chọn environment có baseUrl=http://localhost:8083. Đặt working directory là thư mục service, chọn .local/sample.png cho request upload. Chạy Health rồi Collection Runner theo thứ tự. Token có hạn 1 giờ; chạy lại LocalFixtures để làm mới và import lại environment. Không chia sẻ .local.

## Tests

```powershell
.\mvnw.cmd -B -ntp test
.\mvnw.cmd -B -ntp clean verify
```

verify bao gồm Testcontainers và các gate template. Kết quả thực tế: [verification](docs/profile/verification.md). Các kết quả cũ của v2 không được coi là kết quả của bản chuyển đổi.

## Contracts

[OpenAPI](docs/openapi.json) mô tả API Profile. Error dùng ProblemDetail, event dùng payload của EventEnvelope template; không dùng message/data envelope v2. Kafka/outbox bật; Inbox/Cache/REST Idempotency tắt. Tích hợp Identity/Search thật, vòng đời tài khoản và nguồn địa danh production chưa thuộc bản local này.


## Kiểm tra sau khi chạy local

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-projection.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-restart.ps1
```

Lệnh restart yêu cầu app đang chạy trong Compose (profile app); giữ dữ liệu và phát lại fixture để kiểm tra chống trùng. Hợp đồng với các service khác: [đề xuất tích hợp](docs/profile/integration-contract.proposal.md).

## Security review ? 03/10/2026

Nh?nh s?a ?? rebase tr?n dev `6d192cc`. Gate Trivy bao g?m l?i ch?a c? b?n v?,
kh?ng d?ng danh s?ch ignore chung, tr? exit 1 khi c?n HIGH/CRITICAL v? l?u JSON
artifact c? khi scan th?t b?i. CI xanh theo c?u h?nh c? kh?ng ch?ng minh image h?t CVE.

Bucket m?c ??nh: `profile-assets`. Bucket v? policy ph?i ???c bootstrap tr??c khi app
nh?n file; Profile ch? d?ng credential gi?i h?n Get/Put/Delete/List, kh?ng t?o bucket.
Local Compose bootstrap bucket private b?ng credential th? ri?ng. Production d?ng
`MINIO_ENDPOINT`, `MINIO_PUBLIC_ENDPOINT`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`,
`MINIO_BUCKET` ?? th?ng nh?t v?i DevOps; kh?ng d?ng credential local.

**Ch?a ?? ?i?u ki?n deploy:** image MinIO build hi?n t?i c?n 2 CRITICAL/4 HIGH
trong scan kh?ng l?c; base Profile Debian 13 c?n 8 HIGH. Gi? MinIO cho local; DevOps ch?n storage production. Bootstrap ch? ???c s?a ??
review, ch?a ?p d?ng l?n cluster; image production ch?a ??i. C?n nh?m quy?t ??nh storage ?? v? ho?c x? l?
r?i ro theo t?ng CVE tr??c khi tri?n khai. Xem [security review](docs/security/security-review-2026-10-03.md).
