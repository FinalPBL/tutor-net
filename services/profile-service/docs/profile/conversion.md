# Chuyển Profile v2 sang TutorNET

## Quyết định và phạm vi

Phân loại: COMPOSE nền tảng template với domain Profile; REPLACE_WITH_JUSTIFICATION persistence JDBC ghi bằng JPA và outbox v2 bằng platform outbox. Đích được sinh bằng scripts/create-service.ps1. V2 và database cũ giữ nguyên; không có công cụ nhập dữ liệu cũ trong đợt này.

- Domain Java thuần. Inbound adapters gọi application.port.in; use case gọi outbound ports. Các bảng nghiệp vụ giữ ý nghĩa/cột/constraint từ SQL v2.
- Persistence ghi bằng managed JPA entities, khóa profile trước certificate, lưu phần thay đổi và giữ ID/createdAt của bản ghi còn tồn tại. Read projection dùng native SELECT qua EntityManager, không gọi JDBC từ application.
- Provision dùng khóa advisory theo user trong transaction và unique user_id; tạo hồ sơ + outbox khi thực sự mới. Không thêm Inbox vì yêu cầu hiện tại là idempotency theo user, không phải lịch sử event ID.
- Clock được inject; ID từ Supplier<UUID> nối với IdGenerator của platform. Domain nhận supplier Java thuần, không phụ thuộc platform.
- Kafka + Outbox bật rõ ràng; Cache/Inbox/REST Idempotency giữ tắt. Không thêm ETag/version hay thay đổi quy tắc ghi hiện tại.

## Database mới

Database local profile_template, port 55434, named volumes riêng trong compose.yaml. Flyway chạy core V1, V2 chứa 9 bảng nghiệp vụ, V200 từ template tạo platform_outbox_event. Có flyway_schema_history; tổng mặc định 11 bảng. Không tạo outbox_events cũ. Không chạy SQL init mount, không baseline/reset database v2.

## Hợp đồng thay đổi

Giữ 41 thao tác Profile/health và request/response thành công. Hạ tầng template còn có endpoint client log riêng, không tính là API nghiệp vụ Profile.

Lỗi dùng application/problem+json qua ApiProblemFactory: type/title/status/detail/instance/code/requestId, correlationId/traceId khi có. Lỗi theo trường bổ sung fieldErrors; không bắt buộc fieldErrors/traceId có trong mọi lỗi platform. Không trả envelope message cũ.

Event dùng EventEnvelope của platform: eventId, eventType, eventVersion, occurredAt, producer, traceId, correlationId, causationId, payload. Đây là chuyển đổi contract cho service mới, không tương thích envelope data/aggregateId của v2. Chưa có consumer production cần dual-publish.

Topic local: identity.user-events.v1 và profile.events.v1. Key=userId. Provision payload={userId,fullName}; outbound payload={userId}, type=profile.changed/profile.rate.changed. DLT theo template là <topic>.DLT. Payload sai không retry; lỗi tạm dùng backoff template; gửi DLT thất bại không được coi là recovered.

Publisher dùng claim/lease, retry và DEAD của template; gửi ngoài transaction database, đánh dấu sau acknowledgment. Giữ eventId khi retry. DEAD cần vận hành đối soát và đưa lại PENDING có kiểm soát; không hứa retry vô hạn. Consumer phải chịu được at-least-once.

## Security và tích hợp

Mặc định template DENY_ALL được giữ. Local chọn JWT rõ ràng; service chain cho phép khách đọc Tutor/location/file qua kiểm tra quyền nghiệp vụ. Dùng entrypoint/denied handler và CurrentActorProvider của template. Decoder kiểm tra RS256, issuer, audience, thời hạn; /me yêu cầu sub UUID. Chain quản trị vẫn xác thực JWT và kiểm tra role ADMIN qua Identity.

Identity adapter dùng platformRestClient (local/test connect 1s, read 2s), gọi trực tiếp API-45 bằng HTTP Basic credential riêng của `profile-service`, không cache role/retry HTTP. Không triển khai đăng ký/đăng nhập hoặc quyết định đa role trong Profile.

S3 là adapter riêng; giữ giới hạn file, ký URL và upload/commit/cleanup. Bucket phải được cấp explicit qua `S3_BUCKET`, credentials dùng AWS SDK default chain, và Profile không tự tạo bucket. Advisory lock được giữ để phối hợp sweeper.

## Khác biệt platform cục bộ

Bản sao SecurityConfiguration cho phép JwtDecoder service cung cấp qua ConditionalOnMissingBean; golden template không sửa. Kafka recoverer bật failIfSendResultIsError để tránh commit recovery khi DLT lỗi. Bổ sung starter Kafka và RestClient để kích hoạt auto-configuration của Spring Boot 4; bỏ cấu hình Jackson 2 write-dates-as-timestamps không còn hợp lệ trong Jackson 3. Bean Jackson 2 hỗ trợ các thành phần platform đang dùng Jackson 2 cùng Spring MVC Jackson 3. Chỉ rõ constructor injection cho ClientLogIngestionService và Clock của ApiProblemFactory; chỉ rõ constructor binding của IdempotencyProperties. Test bảo mật dùng TimeConfiguration thật. Mapper Jackson 2 dùng Spring builder để extension của ProblemDetail nằm ở cấp gốc. Không thêm error factory, request context hoặc ID generator thứ hai.

## Nghiệm thu

Chỉ ghi PASS theo kết quả chạy thực tế ở verification.md. Cần unit/domain/ArchUnit, Testcontainers schema/JPA/transaction/Kafka/object storage, Postman và restart. Không giảm ngưỡng JaCoCo 60%, không bỏ integration khi Docker thiếu. Chưa commit/push chuyển đổi.


## Luồng phụ thuộc sau chuyển đổi

```mermaid
flowchart LR
  HTTP[Web controller] --> IN[Application inbound port]
  KAFKA[Identity consumer] --> IN
  IN --> UC[Application use case]
  UC --> DOMAIN[Profile / Certificate domain]
  UC --> OUT[Application outbound port]
  OUT --> JPA[JPA persistence adapter]
  OUT --> IDENTITY[Identity HTTP adapter]
  OUT --> FILE[AWS S3 adapter]
  OUT --> EVENTS[Event journal adapter]
  EVENTS --> OUTBOX[Platform transactional outbox]
  OUTBOX --> BROKER[Kafka]
```

API khu vực đi qua LocationQueryPort. Kiểm tra quyền tải file ở FileAccessService; web adapter chỉ chuyển JWT thành user ID. InternalProjectionService lấy trạng thái hiện tại; controller nội bộ kiểm tra service credential rồi gọi inbound port. Architecture test kiểm tra inbound adapter không inject outbound port trực tiếp.
