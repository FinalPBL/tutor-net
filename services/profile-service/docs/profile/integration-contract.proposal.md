# Hợp đồng tích hợp Profile — đề xuất local

Đây là hợp đồng Profile với Identity đã được triển khai trong nhánh hiện tại. [ADR](../../../../docs/adr/0003-identity-account-management-and-profile-access.md) là nguồn quyết định phía Identity; tài liệu này chỉ mô tả phần Profile sử dụng.

## Identity qua HTTP

Profile xác minh JWT RS256 bằng JWKS, issuer, audience `tutornet-api`, thời hạn và subject. Quyền không lấy từ role do client gửi.

1. `GET /internal/v1/users/{userId}/access-context`: HTTP Basic bằng credential riêng của machine client `profile-service`. OAuth `/oauth2/token` và client-credentials exchange không thuộc Identity contract.
2. Identity authorizes only the `profile-service` credential with `ACCESS_CONTEXT_READ`; user bearer tokens are rejected. Response: `{"userId":"UUID","roles":["TUTOR"],"accountEnabled":true,"version":1}`. Role hỗ trợ: ADMIN, TUTOR, LEARNER. Chính sách đa vai trò do Identity quyết định.
3. HTTP 404 từ access-context được coi là tài khoản không có quyền. Lỗi dependency, sai credential hoặc response sai trả 503 `DEPENDENCY_UNAVAILABLE`; không trả credential trong lỗi. Local đặt connect timeout 1 giây, read timeout 2 giây; không cache hoặc retry HTTP tự động. Ngoài loopback, `IDENTITY_BASE_URL` phải dùng HTTPS, không có userinfo/query/fragment.

## Nhận sự kiện Identity qua Kafka

Topic `identity.user-events.v1`; key bằng UUID userId. Profile accepts two independent v1 event contracts using the platform envelope. Both require a UUID `eventId`, version `1`, non-null `occurredAt`, a payload, and a record key equal to `payload.userId`. The new `identity.user.created` contract requires producer `identity-service`; the legacy `identity.user.provisioned` contract preserves its existing requirement of any nonblank producer. Invalid messages go to `identity.user-events.v1.DLT`; temporary failures use the platform backoff.

### `identity.user.created` — incomplete onboarding

```json
{
  "eventId": "10000000-0000-4000-8000-000000000001",
  "eventType": "identity.user.created",
  "eventVersion": 1,
  "occurredAt": "2026-09-21T00:00:00Z",
  "producer": "identity-service",
  "payload": { "userId": "00000000-0000-4000-8000-000000000001" }
}
```

Profile creates one common row with `fullName=null`, no Learner/Tutor extension, and derives `onboardingStatus=PENDING`. Replays and out-of-order delivery are safe under the user advisory lock and unique `user_id` constraint.

### `identity.user.provisioned` — legacy compatible

```json
{
  "eventId": "10000000-0000-4000-8000-000000000001",
  "eventType": "identity.user.provisioned",
  "eventVersion": 1,
  "occurredAt": "2026-09-21T00:00:00Z",
  "producer": "identity-service",
  "traceId": null,
  "correlationId": null,
  "causationId": null,
  "payload": {
    "userId": "00000000-0000-4000-8000-000000000001",
    "fullName": "Nguyen Van A"
  }
}
```

Tên bắt buộc, tối đa 150 code point. Provision dùng khóa theo user và unique user_id; replay không ghi đè dữ liệu đã sửa. Nếu đã có PENDING profile, hợp lệ `fullName` hoàn tất profile; nếu đã có tên (kể cả tên do chủ sở hữu sửa), không ghi đè.

### Profile SRS amendment — Design B

This service documentation records the approved amendment to FR-PF-01/03/04 and the provisioning/data-model contract: Identity owns accounts and credentials; Profile owns `fullName` and onboarding. `user_profiles.full_name` is nullable only for incomplete onboarding, and authenticated `GET /api/v1/profiles/me` exposes derived `onboardingStatus` (`PENDING` or `COMPLETED`). The authoritative Word SRS is not claimed to be changed because no Word source file was updated or verified in this change.

## Phát thay đổi Profile

Topic `profile.events.v1`, key=userId. Cùng EventEnvelope ở trên, producer là tên ứng dụng, eventType là `profile.changed` hoặc `profile.rate.changed`, eventVersion=1, payload chỉ chứa `userId`.

Ghi outbox trong transaction nghiệp vụ. Publisher gửi Kafka thành công rồi cập nhật trạng thái; retry giữ nguyên event ID. Có thể nhận trùng. Sau số lần thử giới hạn, bản ghi vào DEAD và cần vận hành xử lý; không cam kết exactly-once.

Consumer nên dùng event như thông báo để đọc trạng thái mới nhất qua `GET /internal/v1/profiles/{userId}`. API yêu cầu JWT hợp lệ, client_id khớp cấu hình reader-client-id và scope `profile.projection.read`. Response gồm `userId`, `tutorPublic`, `tutor` (null nếu không công khai). Không dùng event cũ để ghi đè snapshot mới.

## HTTP lỗi

Content-Type `application/problem+json`, trường chuẩn `type`, `title`, `status`, `detail`, `instance`; extension `code`, `timestamp`, `requestId`, cùng correlationId/traceId khi có. `fieldErrors` xuất hiện cho lỗi trường cụ thể. Không dựa vào message/traceId luôn tồn tại như envelope v2. Xem [OpenAPI](../openapi.json) để biết từng thao tác.
