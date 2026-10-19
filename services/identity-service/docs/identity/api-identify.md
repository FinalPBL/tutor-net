# API Identity đã triển khai

Ngày kiểm chứng: **19/10/2026**. Phạm vi đã hoàn thành: **24 API được yêu cầu**, bao gồm health. Chưa hoàn thành toàn bộ 45 API mục tiêu; JWKS và các alias tương thích nằm ngoài số 24.

- **Code:** controller → application port/use case → JDBC adapter, migration V14 trong Identity; không thay golden template cho nghiệp vụ này.
- **Build:** Identity 205 unit/architecture + 30 integration tests; Profile 170 unit/architecture + 35 integration tests. Hai clean verify đều đạt, không failure/error/skipped.
- **Local:** 24/24 API qua 47 lượt HTTP kiểm tra trên Identity thật, PostgreSQL riêng và SMTP Mailpit. Xem [bằng chứng](verification.md), [cách chạy](local-runtime.md).
- **Contract:** [OpenAPI](openapi.yaml), [ADR 0003](../../../../docs/adr/0003-identity-account-management-and-profile-access.md). Hai file danh mục có hậu tố `local` chỉ giữ trên máy, không phát hành lên GitHub.

## Danh sách đã triển khai

| ID | Method / path | Quyền và kết quả |
| --- | --- | --- |
| API-01 | `GET /actuator/health` | Public; 200 UP / 503 khi health DOWN |
| API-02 | `POST /api/v1/auth/register` | Public; email/password → 201 userId, accountId |
| API-03 | `POST /api/v1/auth/email-verifications/confirm` | Public; token → 204 |
| API-04 | `POST /api/v1/auth/email-verifications/resend` | Public; email → 202 chung |
| API-05 | `POST /api/v1/auth/login` | Public; email/password → 200 accessToken, refreshToken, tokenType, expiresIn |
| API-07 | `POST /api/v1/auth/token/refresh` | Refresh token trong body → 200 cặp token mới |
| API-08 | `POST /api/v1/auth/logout` | Refresh token trong body → 204 |
| API-09 | `POST /api/v1/auth/password-reset-requests` | Public; email → 202 chung |
| API-10 | `POST /api/v1/auth/password-resets/confirm` | Public; token/password → 204 |
| API-11 | `GET /api/v1/users/me` | User JWT đang hoạt động → 200 userId, email, roles |
| API-12 | `POST /api/v1/users/me/password` | User JWT; currentPassword/newPassword → 204, thu hồi mọi phiên |
| API-21 | `GET /api/v1/users/me/sessions` | User JWT → 200 mảng session family đang hoạt động |
| API-23 | `DELETE /api/v1/users/me/sessions/{sessionId}` | User JWT, đúng chủ phiên → 204 |
| API-25 | `DELETE /api/v1/users/me/sessions` | User JWT → 204, gồm phiên hiện tại |
| API-27 | `GET /api/v1/admin/users` | ADMIN hiện hành → 200 items/page/size/total; email khớp chính xác sau chuẩn hóa |
| API-28 | `GET /api/v1/admin/users/{userId}` | ADMIN hiện hành → 200 userId/email/status/emailVerified/roles/version |
| API-29 | `POST /api/v1/admin/users/{userId}/lock` | ADMIN; reason → 204, khóa và vô hiệu token cũ |
| API-30 | `POST /api/v1/admin/users/{userId}/unlock` | ADMIN; reason → 204, không phục hồi token đã thu hồi |
| API-35 | `DELETE /api/v1/admin/users/{userId}/sessions` | ADMIN; reason → 204, thu hồi mọi phiên user đích |
| API-36 | `GET /api/v1/admin/roles` | ADMIN → 200 danh mục role cố định |
| API-39 | `GET /api/v1/admin/users/{userId}/roles` | ADMIN → 200 mảng role đang gán |
| API-40 | `PUT /api/v1/admin/users/{userId}/roles/{roleCode}` | ADMIN; reason → 204, gán role trong danh mục |
| API-41 | `DELETE /api/v1/admin/users/{userId}/roles/{roleCode}` | ADMIN; reason → 204, bảo vệ admin cuối cùng |
| API-45 | `GET /internal/v1/users/{userId}/access-context` | Basic credential riêng profile-service → 200 access-context; không dùng user JWT |

## Cấu hình và tương thích

`IDENTITY_AUTH_ENABLED=true` bật xác thực (mặc định tắt). Cần PostgreSQL riêng, RSA keys, issuer/audience và SMTP. `IDENTITY_INTEGRATION_ENABLED=true` bật API-45; Identity nhận BCrypt hash cost 12 qua `IDENTITY_INTEGRATION_SECRET_HASH`, không lưu raw credential trong DB. Không bật Identity Kafka/Outbox/Inbox/Cache/REST Idempotency cho đợt này.

Các route cũ vẫn hoạt động: `/auth/refresh`, `/auth/verification/request`, `/auth/verification/confirm`, `/auth/password/reset/request`, `/auth/password/reset/confirm`, `/auth/me` dưới `/api/v1`. Chúng gọi cùng use case với route TARGET, không phải nghiệp vụ mới. `GET /.well-known/jwks.json` chỉ trả khóa công khai.

Token trả qua JSON, không dùng auth cookie; response token chống cache. Access JWT RS256, `typ=at+jwt`, audience local `tutornet-api`, TTL mặc định 600 giây. Refresh token opaque, lưu hash; family có hạn tuyệt đối mặc định 30 ngày.

## Policy tài khoản, phiên, admin

- Register chỉ nhận email/password và gán LEARNER. Login yêu cầu ACTIVE, email verified và đúng mật khẩu. Không tự tạo Profile.
- Mật khẩu mới chuẩn hóa NFC, tối thiểu 15 code point, tối đa 72 byte UTF-8; không chấp nhận ký tự điều khiển/Unicode lỗi. DTO giới hạn 256 ký tự. Email ASCII được trim/lowercase.
- Session là refresh family; response gồm sessionId, createdAt, lastUsedAt, expiresAt, current. Không có device metadata giả hoặc raw token/hash. `lastUsedAt` là lần cấp/rotate refresh gần nhất, không phải mọi request API.
- Đổi/reset mật khẩu thu hồi mọi phiên và action token; người dùng phải login lại. Gán/thu hồi role hoặc đổi trạng thái tăng auth_version/row_version, thu hồi phiên/action token. Unlock không hồi sinh token cũ.
- Quản trị kiểm tra ADMIN từ DB và phiên hiện hành trong transaction. Role cố định ADMIN/TUTOR/LEARNER; TUTOR không đồng nghĩa chứng chỉ đã được Profile duyệt.
- Guard row khóa trước user row để bảo vệ admin ACTIVE, verified cuối cùng, kể cả hai admin tự hạ quyền đồng thời. Khóa/mở khóa không chuyển DISABLED. Không có API tạo admin công khai.
- Bootstrap admin đầu tiên bằng [script](../../scripts/bootstrap-admin.sql) với user LOCAL đã verified và chưa có ADMIN assignment nào. Không có mật khẩu admin mặc định.
- Mutation admin yêu cầu reason 1–500 ký tự; audit cùng transaction. Không đưa secret/token vào reason. GET user list dùng page từ 0, size 1–100; email là lọc chính xác.

## Lỗi, lặp và ranh giới giao dịch

Lỗi dùng ProblemDetail `application/problem+json`. Input sai 400; thiếu/sai JWT 401; thiếu quyền 403; user/role/phiên không tồn tại hoặc phiên không thuộc caller 404; trạng thái xung đột/admin cuối cùng 409. OpenAPI mô tả DTO và mã cụ thể. Không trả credential trong lỗi.

| Tình huống | Hành vi / giới hạn |
| --- | --- |
| Register commit rồi mất response | Retry có thể 409; không replay 201. Login retry có thể tạo thêm family. |
| Refresh lặp hoặc đồng thời | Token một lần; reuse thu hồi cả family kể cả token vừa cấp. Client tuần tự hóa refresh, không retry mù quáng sau timeout. |
| Logout lặp | Refresh token đúng định dạng nhưng không tồn tại/đã thu hồi vẫn 204. |
| Revoke phiên lặp | Phiên đã biết thuộc caller được revoke lại, miễn caller còn phiên hợp lệ. Thu hồi phiên hiện tại khiến request tiếp theo 401. |
| Admin lock/role lặp | Cùng trạng thái/assignment là no-op; không khôi phục token. Tác động thay đổi có audit và guard transaction. |
| Verify/reset confirm lặp | Token đã tiêu thụ trả lỗi, không replay thành công. |
| Request verify/reset | 202 chung cả email không đủ điều kiện/cooldown/lỗi SMTP; không bảo đảm đã gửi. Cooldown 60 giây theo tài khoản/mục đích. |
| SMTP lỗi register | 503 và rollback DB. SMTP đã gửi nhưng DB commit lỗi vẫn có thể để lại email có link không dùng được. |
| Dependency Profile → Identity lỗi | Fail closed 503; 404 user được coi disabled. Không cache/retry tự động để cấp quyền. |

Đây là transaction cục bộ Identity; không gọi SMTP + DB là ACID xuyên hệ thống. Chưa có Saga/giao dịch bù trừ tự động hay email Outbox. Các request đã qua xác thực không được bảo đảm hủy khi revoke đồng thời.

## Contract Identity–Profile và hiệu lực thu hồi

Profile chọn `IDENTITY_AUTH_MODE=basic`, credential riêng `profile-service`, gọi trực tiếp API-45. HTTPS bắt buộc ngoài loopback; Basic không phải OAuth2. Chế độ `client-credentials` cũ được giữ cho mock, không dùng với Identity này; không có `/oauth2/token`.

Access-context: `userId` UUID, `roles` array, `accountEnabled` = ACTIVE và verified, `version` = row_version. Version tăng khi verify/password/state/role thay đổi; không đại diện trạng thái từng phiên. User JWT không gọi được API nội bộ.

Profile cấu hình issuer/JWKS của Identity và audience `tutornet-api`, chấp nhận access token `at+jwt`. Role/trạng thái hiện hành được đọc qua API-45. Identity kiểm tra sid/auth_version; Profile **chưa kiểm tra sid**. Vì vậy logout/đổi mật khẩu có thể để JWT cũ còn dùng tại Profile đến hết TTL 10 phút cộng clock skew consumer (mặc định 60 giây). Không hứa thu hồi phiên tức thì toàn hệ thống.

## Trạng thái tích hợp được kiểm chứng

Build/test Profile đã đạt trong workspace local, nhưng nhánh phát hành này chỉ chứa Identity. Kiểm thử HTTP hai service thật bằng JWT và access-context **chưa hoàn tất**: lần chạy tiếp tục gặp connection refused trước bước kiểm tra JWT. Không coi unit test adapter hoặc 47 checks Identity là bằng chứng end-to-end Identity–Profile.

## Phần chưa triển khai

21 API ngoài phạm vi chọn; OAuth/OIDC server; phát provision event tin cậy và quyết định nguồn fullName/onboarding; Identity Outbox/email worker; production hardening, rate limit toàn hệ thống, vận hành key rotation và deployment production/Gateway. API client-logs là platform có sẵn, không tính vào 24 thao tác này.
