# TutorNET Profile Service

Bản chuyển đổi từ Profile-Service v2 sang template TutorNET. Code ở service này; bản v2 và database cũ được giữ riêng. Identity integration uses the merged private API-45 Basic-auth contract; local HTTP is only allowed on loopback and non-local deployments must use HTTPS.

## Technology Stack

Java 21, Spring Boot 4.1.1, Maven Wrapper của template, Spring MVC/Security, JPA + Flyway, PostgreSQL 17, Kafka 4.1.0, AWS SDK v2 S3, WireMock 3.13.1. ArchUnit, Testcontainers, Spotless và JaCoCo 60% giữ chuẩn template.

## Project Structure

- domain: Profile, Certificate, Values và invariant Java thuần.
- application/port/in và usecase: hợp đồng đầu vào, transaction, điều phối nghiệp vụ.
- application/port/out: persistence, Identity, file, sự kiện.
- adapter/in/web và messaging: HTTP/Kafka đầu vào.
- adapter/out/persistence, http, storage, messaging: JPA/projection, Identity, one S3-compatible object-storage adapter, outbox adapter.
- platform: nền tảng kế thừa; dùng ProblemDetail, request context, ID, Clock và outbox.
- infrastructure: wiring kỹ thuật riêng của service.

Chi tiết chuyển đổi và các breaking change: [conversion.md](docs/profile/conversion.md).
Đánh giá áp dụng platform, ma trận capability và cổng thiết kế cache:
[platform-conformance.md](docs/profile/platform-conformance.md).

## Run Local (PowerShell)

Chạy trong services/profile-service, cần JDK 21 và Docker Desktop Linux containers:

```powershell
$env:S3_BUCKET = '<caller-supplied-bucket>'
java scripts/LocalFixtures.java
docker compose up -d --wait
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
| Object storage | Amazon S3 via the default AWS credential chain; `S3_BUCKET` is required |

Flyway tạo database schema mới; không dùng SQL init của v2. Compose có volume riêng, không xóa volume khi thử lại. Local và production đều dùng Amazon S3; đặt `S3_BUCKET` explicit và cấp credentials qua AWS SDK default credential chain (EC2 role trong production). Profile không tự tạo bucket và không dùng static credentials hoặc endpoint override.

## Postman

Import postman/profile-service.postman_collection.json và .local/postman.local.private.json; chọn environment có baseUrl=http://localhost:8083. Đặt working directory là thư mục service, chọn .local/sample.png cho request upload. Chạy Health rồi Collection Runner theo thứ tự. Token có hạn 1 giờ; chạy lại LocalFixtures để làm mới và import lại environment. Không chia sẻ .local.

## Tests

```powershell
.\mvnw.cmd -B -ntp test
.\mvnw.cmd -B -ntp clean verify
```

verify bao gồm Testcontainers và các gate template. Kết quả thực tế: [verification](docs/profile/verification.md). Các kết quả cũ của v2 không được coi là kết quả của bản chuyển đổi.

## Contracts

[OpenAPI](docs/openapi.json) mô tả API Profile. Error dùng ProblemDetail, event dùng payload của EventEnvelope template; không dùng message/data envelope v2. Kafka/outbox bật; Inbox/Cache/REST Idempotency và client-log ingestion tắt theo mặc định. Kafka và Outbox là bắt buộc ở môi trường ngoài `local`/`test`; tắt Kafka sẽ ngừng nhận sự kiện Identity, còn tắt Outbox khiến thao tác cần phát sự kiện thất bại rõ ràng thay vì bỏ sự kiện. Tích hợp Identity/Search thật, vòng đời tài khoản và nguồn địa danh production chưa thuộc bản local này.


## Kiểm tra sau khi chạy local

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-projection.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-restart.ps1
```

Lệnh restart yêu cầu app đang chạy trong Compose (profile app); giữ dữ liệu và phát lại fixture để kiểm tra chống trùng. Hợp đồng với các service khác: [đề xuất tích hợp](docs/profile/integration-contract.proposal.md).
