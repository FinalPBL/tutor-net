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

## Security review - 03/10/2026

The branch is rebased onto dev `870c85c`. Profile Trivy gates include unfixed findings,
do not use the shared ignore list, fail on HIGH/CRITICAL and retain JSON artifacts
on failure. The MinIO gate matches dev: it excludes unfixed findings from blocking,
while a separate unfiltered scan retains them in the JSON artifact. The service image gate pins Trivy 0.74.0, matching local verification.

Default bucket: `profile-assets`. Bootstrap a private bucket and least-privilege
policy before uploads. Profile uses Get/Put/Delete/List permissions; it does not
create buckets. Production storage credentials and endpoints belong to DevOps.

The Profile runtime now uses a digest-pinned Temurin Java 21 Alpine image,
non-root UID/GID 65532 and headless mode. See the
[runtime verification](docs/security/profile-runtime-2026-10-03.md) for actual
scan results and packaged-image tests.

**MinIO remains vulnerable:** the locally built MinIO image still has
2 CRITICAL/4 HIGH findings in the earlier unfiltered scan. MinIO remains a local
storage option; DevOps selects production storage. No deployment was performed.
The rebase preserves dev's GHCR MinIO manifest references and pull secret.
See the [earlier security review](docs/security/security-review-2026-10-03.md).


## CI compatibility after the dev infrastructure cleanup - 2026-11-02

Dev removed the legacy VM2 Kubernetes data workloads. Local Compose and
`ProfileApiIT` now read the unchanged least-privilege bucket policy from
[`config/minio/profile-policy.json`](config/minio/profile-policy.json), rather
than extracting it from the deleted Kubernetes ConfigMap. This is local/test
bootstrap configuration; it does not recreate Kubernetes resources or deploy storage.

Profile pins the CI-reported fixes for LZ4 1.11.4, Guava 33.7.2-jre and Snappy
1.1.10.9. Its Java 21 runtime uses a new digest-pinned Temurin 21.0.13+9 image.
The MinIO source build uses Go 1.26.10 and updated Go dependencies; the MinIO/MC
source releases and non-root execution remain unchanged.

Trivy gate policies are unchanged. Profile scans include unfixed HIGH/CRITICAL
findings and use an empty ignore file. MinIO retains an unfiltered report as well
as the existing DevOps gate that excludes unfixed findings. Passing that MinIO
gate does not mean its six remaining upstream findings have been patched.
See [verification](docs/profile/verification.md) for results actually executed.
