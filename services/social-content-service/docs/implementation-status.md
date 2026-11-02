# Social Content Service — Bàn giao triển khai

Ngày kiểm kê: **03/11/2026**, múi giờ Asia/Bangkok.

PR: [#39 — Social Content Service](https://github.com/FinalPBL/tutor-net/pull/39),
`feat/social-content-service` → `dev`.

Báo cáo đối chiếu mã nguồn tại commit
`05cadfea6a9c04e83d8e8b03ae1aed7b4e80a696`. Các commit tài liệu sau đó
không thay thế bằng chứng kiểm thử của commit này. Trạng thái CI của HEAD mới
xem trực tiếp trong PR.

## 1. Kết luận hiện tại

Đã có implementation cho Post, Comment phẳng, Like toggle, moderation cơ bản,
PostgreSQL, presigned upload và transactional outbox. Build, integration test
PostgreSQL/Kafka và pipeline xuất image đã chạy thành công trên GitHub.

**Còn các khoảng trống về kiểm thử nghiệp vụ/API, xác nhận quyền Admin, tích hợp
Identity/MinIO/Feed và triển khai môi trường thực tế.** CI xanh chưa đủ để kết
luận toàn bộ tiêu chí nghiệm thu nghiệp vụ hoặc triển khai production đã hoàn tất.

## 2. Các thay đổi đã thực hiện

### 2.1. Khởi tạo và tổ chức service

- Khởi tạo từ golden template bằng `scripts/create-service.ps1`.
- Service: `services/social-content-service`; package: `com.tutornet.socialcontent`.
- Java 21, Spring Boot 4.1.1; kế thừa error response ProblemDetail, request context,
  logging, metrics, health probes, Flyway và kiểm tra kiến trúc của template.
- Luồng hiện tại: `SocialContentController` → `SocialContentUseCase` → các outbound
  port → JDBC/MinIO presigner/outbox adapter. Controller đang phụ thuộc trực tiếp
  concrete use case; chưa có inbound port riêng cho nghiệp vụ (xem mục 5).
- Kafka và Outbox được bật cho hợp đồng Feed đã chọn. Inbox, Redis cache và REST
  idempotency mặc định tắt. Các capability còn tồn tại trong template không có
  nghĩa là service đã sử dụng chúng trong nghiệp vụ.
- Tách nhánh từ `dev`, chỉ đưa Social Content, event contract, service inventory
  và workflow liên quan vào PR; không đưa các thay đổi Profile đang làm dở vào đây.

### 2.2. PostgreSQL và migration

Nguồn thiết kế ban đầu: `Database/Social Content Service.sql` trong workspace.
Migration thuộc service: [`V2__social_content.sql`](../src/main/resources/db/migration/core/V2__social_content.sql).

| Phần | Đã triển khai |
| --- | --- |
| `posts` | UUID PK, author UUID, text, một object key ảnh nullable, status, timestamp |
| `comments` | UUID PK, Post UUID, author UUID, text, status, timestamp; không có parent comment |
| `post_likes` | PK kép `(post_id, user_id)`, timestamp; một Like/User/Post |
| Visibility | CHECK constraint `ACTIVE`/`HIDDEN`; content không được blank |
| Index | Các index author/status/Post/User và timestamp theo schema; index đọc mới nhất dùng `DESC` |
| FK | Chỉ `comments.post_id` và `post_likes.post_id` → `posts.id`, `ON DELETE CASCADE` |
| User reference | UUID logic, không tạo FK sang Identity hoặc database service khác |
| Delete | Xóa Post vật lý kéo theo Comment/Like; không tự xóa object MinIO |

**Điều chỉnh có chủ đích so với SQL ban đầu:** tái sử dụng bảng
`platform_outbox_event` và migration optional Outbox của template; không tạo thêm
bảng `outbox_events` riêng. Bảng platform có trạng thái, retry, claim token và lease
cho publisher. Ngoài ra bổ sung CHECK/default trạng thái, CHECK content và cascade
delete. Reviewer cần duyệt các khác biệt này; migration không phải bản sao nguyên
văn SQL thiết kế.

### 2.3. API và hành vi hiện có

Danh sách method/path: [README — API v1](../README.md#api-v1).
Implementation: [controller](../src/main/java/com/tutornet/socialcontent/adapter/in/web/SocialContentController.java),
[use case](../src/main/java/com/tutornet/socialcontent/application/usecase/SocialContentUseCase.java),
[JDBC adapter](../src/main/java/com/tutornet/socialcontent/adapter/out/persistence/JdbcSocialContentRepository.java).

- Post: tạo, xem chi tiết, list, sửa và xóa. Tạo/sửa đòi role Learner hoặc Tutor;
  sửa kiểm tra ownership và từ chối Post `HIDDEN`.
- Comment: tạo, list và xóa; không có API sửa Comment hoặc nested reply.
- Like: bấm lần đầu insert, bấm lại delete; transaction khóa hàng Post khi toggle,
  kiểm tra lại trạng thái và dùng PK kép ngăn bản ghi trùng.
- List Post/Comment chỉ trả `ACTIVE`, mới nhất trước, thêm UUID làm thứ tự phụ.
  Dùng `limit`/`offset`; limit được chặn trong 1–100, offset âm đưa về 0.
  Response list hiện là danh sách, không có total count/cursor.
- Public detail Post loại `HIDDEN`; Admin có thể xem Post ẩn qua detail.
  Chưa có màn/API danh sách riêng để Admin duyệt toàn bộ nội dung bị ẩn.
- Post ẩn không cho Comment hoặc Like mới trong luồng kiểm tra hiện tại;
  danh sách Comment của Post ẩn trả not found.
- Admin hide/restore Post và Comment. Restore Post phát `PostUpdated`.
- Owner có thể xóa nội dung của mình; **code còn cho Admin xóa Post/Comment của
  người khác**. Đây là điểm khác kế hoạch đã duyệt, cần quyết định trước merge.
- Create/update Post kiểm tra object key dài tối đa 512 ký tự và thuộc prefix
  `posts/{actorId}/`; mỗi Post giữ tối đa một key.

### 2.4. Security

- Mặc định ngoài local/test: `SECURITY_MODE=DENY_ALL`.
- JWT mode kiểm tra chữ ký qua issuer/JWKS, issuer, audience, thời gian và token
  type `JWT`/`at+jwt`; cần claim `sub` là UUID.
- `SpringSecurityCurrentActorProvider` đọc mảng `roles`, ánh xạ role sang authority;
  controller kiểm tra Learner/Tutor/Admin; use case kiểm tra ownership.
- JWT mode cho đọc public các route GET Post/Comment được khai báo; các lệnh ghi
  yêu cầu xác thực và role tương ứng. Health endpoint được phép truy cập.
- Local profile mặc định `PERMIT_ALL` nếu không đặt `SECURITY_MODE`; các lệnh ghi
  vẫn kiểm tra actor trong controller. `.env.example` đặt `DENY_ALL`. Chưa xác nhận
  luồng đăng nhập và thao tác API với token thật của Identity.
- Chưa có thay đổi route Gateway hay cấu hình production để bật JWT cho service.

### 2.5. MinIO

- Endpoint cấp presigned **PUT** URL bằng AWS Signature v4, client upload trực tiếp.
- Key do service cấp có dạng `posts/{userId}/{uuid}`; API trả key, URL, content type.
- Content type được chấp nhận hiện tại: JPEG, PNG, WebP, GIF; danh sách đang hardcode.
- TTL cấu hình được; mặc định 10 phút. Presigner kiểm tra TTL dương và không quá 7 ngày.
- PostgreSQL lưu key, không lưu binary. Compose local có bước tạo bucket.
- **Chưa kiểm chứng chữ ký bằng upload vào MinIO thật.** Test hiện chỉ kiểm tra
  cấu trúc URL và một cấu hình TTL không hợp lệ.
- Presign là thao tác ký offline: không kết nối storage để kiểm tra bucket hoặc
  phát hiện MinIO đang mất kết nối; client có thể nhận URL rồi upload thất bại.
- Chưa có giới hạn dung lượng ảnh được enforce qua upload, kiểm tra byte ảnh,
  xác nhận object tồn tại, endpoint cấp URL đọc ảnh riêng, hoặc xử lý object mồ côi
  khi đổi/xóa Post. Prefix ownership không thay thế xác minh object đã upload.

### 2.6. Events và Outbox

Contract hiện tại: [Social Content Events v1](../../../contracts/events/social-content-events-v1.md).

- `PostCreated`, `PostUpdated`, `PostHidden`, `PostDeleted`, version 1.
- Topic mặc định `social-content.events.v1`; Kafka key là `postId`.
- Snapshot create/update gồm Post ID, author ID, content, image key, status và timestamps.
- Hide/delete có payload tối thiểu theo contract; restore dùng `PostUpdated`.
- Ghi business data và outbox trong cùng transaction. Test đã gây lỗi insert outbox
  bằng PostgreSQL trigger và xác nhận Post không bị lưu một phần.
- Publisher tái sử dụng platform Outbox, retry/lease và Kafka. Delivery là
  **at least once**; Feed phải deduplicate theo `eventId` và xử lý replay.
- Không có event Comment/Like trong v1; không triển khai Feed consumer/projection.
- Contract hiện là Markdown; chưa có JSON Schema/AsyncAPI hay kiểm thử tương thích
  đầy đủ cho cả bốn loại event với consumer Feed.

### 2.7. Các bản sửa để application khởi động và pipeline chạy được

- Thêm REST client starter và Kafka starter phù hợp autoconfiguration Boot 4.
- Cấu hình Jackson 2 ObjectMapper cho platform đang dùng Jackson 2; bỏ thuộc tính
  serialization không hợp lệ với Jackson 3 của Boot 4.
- Sửa constructor injection của `ClientLogIngestionService` và constructor binding
  của `IdempotencyProperties` trong bản sao service.
- Chuyển `Instant` sang JDBC `Timestamp` khi ghi Post/Comment/Like vào PostgreSQL.
- Thay Dockerfile placeholder bằng image chạy JAR thật; cấu hình `.dockerignore`
  cho phép copy đúng JAR đã build.
- Pin runtime Temurin 21 Alpine bằng digest; process dùng UID/GID `65532:65532`.
- Nâng/pin bản vá Tomcat/Jackson và dependency management cho Kafka compression
  (`lz4-java` 1.11.4, `snappy-java` 1.1.10.9) sau khi scan phát hiện dependency cũ.
  Không thêm ignore CVE hoặc hạ gate HIGH/CRITICAL.
- Bỏ workflow lồng trong service mà GitHub không thực thi; dùng workflow ở root.

## 3. CI và bằng chứng đã kiểm chứng

Workflow: [Social Content Service CI](../../../.github/workflows/social-content-service-ci.yml).
Run đã thành công cho commit code nêu trên:
[41494642334](https://github.com/FinalPBL/tutor-net/actions/runs/41494642334).

| Kiểm tra | Kết quả tại commit `05cadfe` |
| --- | --- |
| Maven Wrapper `-U -B -ntp clean verify` trên GitHub Ubuntu | PASS |
| Unit test | 140 đạt, 0 lỗi, 0 bỏ qua; gồm các test kế thừa platform |
| `DatabaseMigrationIT` | 7 đạt với PostgreSQL Testcontainers |
| `SocialContentRuntimeIT` | 3 đạt với PostgreSQL/Kafka Testcontainers |
| Gate integration | Bắt buộc có report, có test và không có test bị skip |
| Formatting, ArchUnit, JaCoCo | PASS trong Maven verify; ngưỡng JaCoCo vẫn 60% |
| Gitleaks | PASS, quét service và event contracts |
| CodeQL | PASS gate HIGH/CRITICAL; SARIF giữ trong artifact, không upload Code Scanning |
| Docker build và Java runtime không root | PASS |
| Trivy image | 0 HIGH/CRITICAL |
| Trivy SBOM | 0 HIGH/CRITICAL |
| Publish GHCR | PASS, chỉ sau các gate thành công |

**Image đã publish:**

```text
ghcr.io/finalpbl/tutor-net/social-content-service:05cadfea6a9c04e83d8e8b03ae1aed7b4e80a696
sha256:f816b026fb265e4558884d9e32ca4d5abadc8a64358bcf8cab8944784ba556a1
```

Artifact `social-content-verification` chứa XML test reports, SBOM và hai báo cáo
Trivy JSON; `social-content-codeql` chứa SARIF. Có thể hết hạn theo retention của Actions.
Các kết quả vulnerability là tại thời điểm scan, không phải bảo đảm cho các lần scan sau.

Runtime test chứng minh application boot, health trả 200, mặc định từ chối request,
ghi Post/Comment, Like toggle, gửi `PostCreated` tới Kafka thật và rollback khi
outbox insert lỗi. Các lệnh nghiệp vụ trong test này gọi use case trực tiếp;
**không chứng minh luồng HTTP ghi bằng JWT đã được kiểm thử**.

## 4. Cấu hình vận hành và phạm vi CD

| Nhóm | Biến môi trường cần DevOps đối chiếu |
| --- | --- |
| HTTP | `APP_PORT` (container mặc định 8080), `SERVICE_NAME` |
| Database | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_MAX_SIZE`, `DB_POOL_MIN_IDLE` |
| JWT | `SECURITY_MODE`, `JWT_ISSUER_URI`, `JWT_JWK_SET_URI` nếu dùng, `JWT_AUDIENCE` |
| Kafka | `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_ENABLED`, `OUTBOX_ENABLED`, `SOCIAL_CONTENT_EVENTS_TOPIC`, `OUTBOX_POLL_INTERVAL_MS` |
| MinIO | `MINIO_ENDPOINT`, `MINIO_REGION`, `MINIO_BUCKET`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_PRESIGN_TTL` |
| Browser | `CORS_ENABLED`, `CORS_ALLOWED_ORIGINS`; CORS của bucket MinIO cần cấu hình riêng |
| Observability | `LOG_FILE`, các biến log rotation trong `application.yml`, `TRACING_SAMPLE_PROBABILITY` |

Nguồn chính xác: [`application.yml`](../src/main/resources/application.yml),
[`.env.example`](../.env.example), [Compose local](../compose.yaml).
Các giá trị mặc định/local là phục vụ phát triển, cần cấp credentials thật bằng secret
management của môi trường. Chưa có cấu hình Kafka SASL/TLS riêng cho môi trường triển khai.

Local host ports: app **8085**, PostgreSQL **55437**, Kafka **59096**,
MinIO API **59000**, MinIO console **59001**. Container app vẫn **8080**.
Compose hiện khởi động dependencies; README hướng dẫn chạy application bằng Maven.
Compose dùng Kafka plaintext và các thiết lập phát triển, chưa được dùng làm stack production.

- Health: `/actuator/health`, probes `/actuator/health/liveness` và
  `/actuator/health/readiness` được bật. Chưa thêm health check MinIO riêng.
- Metrics/Prometheus được khai báo trong Actuator; quyền truy cập và collector cần
  được cấu hình ở môi trường thật.
- **CD hiện tại kết thúc ở publish image lên GHCR** cho push branch thành công;
  pull request chỉ kiểm tra, không publish image.
- Chưa tạo/áp dụng deployment production, Helm/Kubernetes, Gateway route, domain/TLS,
  registry pull secret, autoscaling, backup/restore hoặc migration rollout/rollback
  cho môi trường thật. Cần chọn deployment target và được duyệt trước khi triển khai.

## 5. Việc còn thiếu và đề xuất người xử lý

Các mục dưới đây ghi nhận công việc còn lại, không phải thay đổi đã thực hiện.

| Ưu tiên | Việc còn lại / điểm cần quyết định | Đề xuất phụ trách |
| --- | --- | --- |
| Trước merge | Quyết định giữ hay bỏ quyền Admin xóa vật lý Post/Comment vì rộng hơn kế hoạch owner-only | Backend + người duyệt nghiệp vụ |
| Trước merge | Thêm test HTTP/JWT cho Learner/Tutor/Admin/anonymous, ownership, hidden Post/Comment, moderation, upload và response lỗi | Backend/QA |
| Trước merge | Rà kiến trúc controller gọi concrete use case; bổ sung inbound port nếu giữ đúng quy định `Controller → port → use case` | Backend |
| Trước nghiệm thu | Test migration đầy đủ kiểu dữ liệu, PK kép, mọi index/FK và CHECK constraint; hiện mới xác nhận bảng/cột chính và một phần FK | Backend/QA |
| Trước nghiệm thu | Test create/update/hide/restore/delete event, envelope/version/payload, rollback của từng mutation và tương thích consumer | Backend + Feed |
| Trước nghiệm thu | Upload thật vào MinIO bằng URL được cấp; thử sai content type, URL hết hạn, bucket thiếu, endpoint lỗi và storage unavailable | Backend/QA + DevOps |
| Trước nghiệm thu | Xác nhận giới hạn dung lượng/định dạng ảnh, cách cung cấp URL đọc, kiểm tra object tồn tại và chính sách dọn object | Backend + sản phẩm + DevOps |
| Trước triển khai | Kiểm chứng issuer/audience/JWKS/roles/sub với token thật; chốt và bật JWT cho môi trường | Identity + Backend + DevOps |
| Trước triển khai | Provision database riêng, bucket/CORS/policy, Kafka topic/ACL và cấu hình TLS/SASL nếu môi trường yêu cầu | DevOps |
| Trước triển khai | Kiểm tra Feed nhận create/update/hide/restore/delete, deduplicate/replay và xử lý thứ tự sự kiện | Feed + QA |
| Trước triển khai | Rà concurrency của update/moderation/comment; createComment kiểm tra ACTIVE trước insert nhưng chưa khóa Post như Like toggle | Backend |
| Theo mục tiêu vận hành | Tải thử query/count/pagination, kích thước pool, log volume, backlog outbox; quy trình xử lý DEAD/replay và retention | Backend + DevOps |
| Khi chọn môi trường | Gateway routing, manifests/Helm, secrets, pull image, probes, resource limits, rollout/rollback, backup và cảnh báo | DevOps |

Chưa có bộ API business test chuyên biệt bao phủ toàn bộ controller;
`SocialContentUseCaseTest` hiện có 6 test và `MinioPresignerTest` có 2 test.
Số 150 bao gồm nhiều test platform được kế thừa, không phải 150 kịch bản Social Content.
Chưa có test tải hoặc concurrency chuyên biệt và chưa chạy end-to-end cùng Identity/Feed.

## 6. Các phần chủ động nằm ngoài phạm vi

- Tutoring Opportunity/Tutor Job Card và nghiệp vụ Marketplace.
- News Feed, ranking và projection consumer của Feed Service.
- Nested comment/thread, chỉnh sửa Comment, nhiều reaction khác Like.
- Report/appeal workflow, audit moderation đầy đủ, Messaging và Notification.
- Không thêm Redis cache, inbox hay idempotency nghiệp vụ khi chưa có yêu cầu.

Các mục này không nên được coi là lỗi thiếu implementation của phạm vi PR hiện tại.

## 7. Sự cố môi trường local và trạng thái bàn giao

- Lần scan Trivy local tải Java vulnerability DB làm ổ C đầy và Docker Desktop
  không dùng được. Người dùng đã chọn tự giải phóng ổ C.
- Hai ZIP Maven Wrapper từng tạm chuyển sang D đã được khôi phục đúng đường dẫn
  cũ trên C và xác minh SHA256 khớp. Không chuyển Maven repository sang ổ khác.
- Lần kiểm tra Docker cuối trước báo cáo chưa kết nối được engine. Volume tạm
  `social-content-trivy-cache` và image `social-content-ci:local` do lượt kiểm tra
  tạo chưa xác nhận dọn xong. Khi Docker hoạt động lại, chỉ dọn đúng tài nguyên tạm
  này sau khi kiểm tra container đang dùng; không chạy prune diện rộng.
- Local `clean verify` trước bản pin dependency cuối đã đạt; lần chạy sau bị lỗi
  ghi file do đầy ổ C. Bằng chứng hoàn chỉnh cho commit cuối là run GitHub ở mục 3.
  Không ghi nhận lần local lỗi môi trường đó là PASS.

## 8. Lịch sử commit chính

| Commit | Nội dung |
| --- | --- |
| `7ef749c` | Khởi tạo service, nghiệp vụ, schema, MinIO presign và Post events; tách từ `dev` |
| `f0148e4` | Sửa runtime, thêm full application integration tests, Docker image và pipeline CI/security/publish |
| `05cadfe` | Pin dependency Kafka compression đã vá để image/SBOM vượt gate bảo mật |

Review code, bổ sung test còn thiếu và chốt các quyết định ở mục 5 trong PR #39.
PR chưa được merge và chưa có production deployment được xác nhận tại thời điểm kiểm kê.
