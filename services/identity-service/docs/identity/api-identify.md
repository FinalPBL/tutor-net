# API Identity đã triển khai

Phạm vi code: **45 API mục tiêu**, bao gồm health; alias và JWKS không tính thêm.
Build hiện tại: **207 unit/architecture + 40 integration tests** đạt.
Google 06/19/20 đã kiểm thử với JWT ký trong test; **chưa xác minh Google thật**.
Bằng chứng HTTP local và các giới hạn xem [verification.md](verification.md).

- Controller → application port/use case → JDBC adapter; migration mới V15.
- [OpenAPI](openapi.yaml), [contract phần bổ sung](remaining-api-contract.md).
- Không bật Outbox/Kafka và không provision Profile trong thay đổi này.

## Danh sách đã triển khai

| ID | Method / path | Chức năng |
| --- | --- | --- |
| API-01 | `GET /actuator/health` | Kiểm tra tình trạng hoạt động của service. |
| API-02 | `POST /api/v1/auth/register` | Chỉ nhận email, trả 202 rỗng đồng nhất; chưa tạo tài khoản. |
| API-03 | `POST /api/v1/auth/registrations/complete` | Hoàn tất bằng token và mật khẩu mới, trả 200 cùng userId/accountId. |
| API-04 | `POST /api/v1/auth/email-verifications/resend` | Gửi lại email xác minh, có cooldown. |
| API-05 | `POST /api/v1/auth/login` | Đăng nhập tài khoản ACTIVE đã xác minh email, cấp access và refresh token. |
| API-06 | `POST /api/v1/auth/google` | Đăng nhập bằng Google. |
| API-07 | `POST /api/v1/auth/token/refresh` | Xoay vòng refresh token và cấp cặp token mới. |
| API-08 | `POST /api/v1/auth/logout` | Đăng xuất và thu hồi phiên tương ứng với refresh token. |
| API-09 | `POST /api/v1/auth/password-reset-requests` | Yêu cầu gửi email đặt lại mật khẩu. |
| API-10 | `POST /api/v1/auth/password-resets/confirm` | Đặt lại mật khẩu bằng token và vô hiệu các phiên cũ. |
| API-11 | `GET /api/v1/users/me` | Lấy thông tin người dùng đang đăng nhập. |
| API-12 | `POST /api/v1/users/me/password` | Đổi mật khẩu bằng mật khẩu hiện tại và thu hồi mọi phiên. |
| API-13 | `GET /api/v1/usernames/{username}/availability` | Kiểm tra username có thể sử dụng; cần chốt quyền sở hữu username. |
| API-14 | `PUT /api/v1/users/me/username` | Đổi username của người dùng. |
| API-15 | `POST /api/v1/users/me/email-change-requests` | Yêu cầu đổi email đăng nhập. |
| API-16 | `POST /api/v1/users/me/email-changes/confirm` | Xác minh và hoàn tất đổi email. |
| API-17 | `POST /api/v1/users/me/email-change-requests/resend` | Gửi lại email xác nhận đổi địa chỉ email. |
| API-18 | `GET /api/v1/users/me/auth-accounts` | Xem các phương thức đăng nhập đã liên kết. |
| API-19 | `POST /api/v1/users/me/auth-accounts/google` | Liên kết tài khoản Google với người dùng hiện tại. |
| API-20 | `DELETE /api/v1/users/me/auth-accounts/google` | Gỡ liên kết Google, bảo đảm còn phương thức đăng nhập hoặc khôi phục. |
| API-21 | `GET /api/v1/users/me/sessions` | Liệt kê các phiên đăng nhập đang hoạt động của bản thân. |
| API-22 | `GET /api/v1/users/me/sessions/{sessionId}` | Xem chi tiết một phiên của bản thân. |
| API-23 | `DELETE /api/v1/users/me/sessions/{sessionId}` | Thu hồi một phiên thuộc sở hữu của người dùng. |
| API-24 | `DELETE /api/v1/users/me/sessions/others` | Thu hồi các phiên khác, giữ lại phiên hiện tại. |
| API-25 | `DELETE /api/v1/users/me/sessions` | Thu hồi toàn bộ phiên của bản thân, gồm phiên hiện tại. |
| API-26 | `POST /api/v1/users/me/disable` | Người dùng tự vô hiệu hóa tài khoản; cần chốt vòng đời và xử lý liên dịch vụ. |
| API-27 | `GET /api/v1/admin/users` | Admin xem danh sách người dùng có phân trang và lọc email chính xác sau chuẩn hóa. |
| API-28 | `GET /api/v1/admin/users/{userId}` | Admin xem chi tiết tài khoản, trạng thái xác minh và role. |
| API-29 | `POST /api/v1/admin/users/{userId}/lock` | Admin khóa tài khoản có lý do và vô hiệu token cũ. |
| API-30 | `POST /api/v1/admin/users/{userId}/unlock` | Admin mở khóa tài khoản, không khôi phục các phiên đã thu hồi. |
| API-31 | `POST /api/v1/admin/users/{userId}/disable` | Admin vô hiệu hóa tài khoản theo trạng thái DISABLED; cần phân biệt với khóa. |
| API-32 | `POST /api/v1/admin/users/{userId}/enable` | Admin kích hoạt lại tài khoản DISABLED theo chính sách khôi phục. |
| API-33 | `GET /api/v1/admin/users/{userId}/sessions` | Admin xem các phiên của một người dùng. |
| API-34 | `DELETE /api/v1/admin/users/{userId}/sessions/{sessionId}` | Admin thu hồi một phiên cụ thể của người dùng. |
| API-35 | `DELETE /api/v1/admin/users/{userId}/sessions` | Admin thu hồi toàn bộ phiên của người dùng, có lý do và audit. |
| API-36 | `GET /api/v1/admin/roles` | Xem danh mục role cố định ADMIN, TUTOR, LEARNER. |
| API-37 | `GET /api/v1/admin/roles/{roleCode}` | Xem chi tiết một role. |
| API-38 | `GET /api/v1/admin/permissions` | Xem danh mục permission khi triển khai phân quyền động. |
| API-39 | `GET /api/v1/admin/users/{userId}/roles` | Xem các role đang gán cho người dùng. |
| API-40 | `PUT /api/v1/admin/users/{userId}/roles/{roleCode}` | Gán role có sẵn cho người dùng và vô hiệu token cũ. |
| API-41 | `DELETE /api/v1/admin/users/{userId}/roles/{roleCode}` | Thu hồi role, vô hiệu token cũ và bảo vệ admin hoạt động cuối cùng. |
| API-42 | `GET /api/v1/admin/roles/{roleCode}/permissions` | Xem các permission của role khi có phân quyền động. |
| API-43 | `PUT /api/v1/admin/roles/{roleCode}/permissions/{permissionCode}` | Gán permission cho role khi có chính sách quản lý quyền động. |
| API-44 | `DELETE /api/v1/admin/roles/{roleCode}/permissions/{permissionCode}` | Thu hồi permission khỏi role và xử lý hiệu lực quyền hiện có. |
| API-45 | `GET /internal/v1/users/{userId}/access-context` | Cung cấp userId, roles, accountEnabled và version cho Profile qua Basic credential riêng; không provision Profile. |

## Cấu hình và tương thích

`IDENTITY_AUTH_ENABLED=true` bật xác thực (mặc định tắt). Cần PostgreSQL riêng, RSA keys, issuer/audience và SMTP. `IDENTITY_INTEGRATION_ENABLED=true` bật API-45; Identity nhận `{sha256}` hash của machine secret ngẫu nhiên 256 bit (hoặc BCrypt cost 12 cũ) qua `IDENTITY_INTEGRATION_SECRET_HASH`, không lưu raw credential trong DB. Không bật Identity Kafka/Outbox/Inbox/Cache/REST Idempotency cho đợt này.

Hai route token-only `/auth/verification/confirm` và `/auth/email-verifications/confirm` đã ngừng kích hoạt tài khoản (trả 400). Xem [contract v2](email-first-registration.md). Các alias còn lại: `/auth/refresh`, `/auth/verification/request`, `/auth/password/reset/request`, `/auth/password/reset/confirm`, `/auth/me` dưới `/api/v1`. Chúng gọi cùng use case với route TARGET, không phải nghiệp vụ mới. `GET /.well-known/jwks.json` chỉ trả khóa công khai.

Token trả qua JSON, không dùng auth cookie; response token chống cache. Access JWT RS256, `typ=at+jwt`, audience local `tutornet-api`, TTL mặc định 600 giây. Refresh token opaque, lưu hash; family có hạn tuyệt đối mặc định 30 ngày.

## Policy tài khoản, phiên, admin

- Register chỉ nhận email và trả 202. Hoàn tất bằng token + mật khẩu mới mới tạo user verified, gán LEARNER. Login yêu cầu ACTIVE, email verified và đúng mật khẩu. Không tự tạo Profile.
- Mật khẩu mới chuẩn hóa NFC, tối thiểu 15 code point, tối đa 72 byte UTF-8; không chấp nhận ký tự điều khiển/Unicode lỗi. DTO giới hạn 256 ký tự. Email ASCII được trim/lowercase.
- Session là refresh family; response gồm sessionId, createdAt, lastUsedAt, expiresAt, current. Không có device metadata giả hoặc raw token/hash. `lastUsedAt` là lần cấp/rotate refresh gần nhất, không phải mọi request API.
- Đổi/reset mật khẩu thu hồi mọi phiên và action token; người dùng phải login lại. Gán/thu hồi role hoặc đổi trạng thái tăng auth_version/row_version, thu hồi phiên/action token. Unlock không hồi sinh token cũ.
- Quản trị kiểm tra ADMIN hoặc permission vận hành tương ứng từ DB và phiên hiện hành trong transaction; thay đổi role/permission vẫn chỉ ADMIN. Role cố định ADMIN/TUTOR/LEARNER; TUTOR không đồng nghĩa chứng chỉ đã được Profile duyệt.
- Guard row khóa trước user row để bảo vệ admin ACTIVE, verified cuối cùng, kể cả hai admin tự hạ quyền đồng thời. Khóa/mở khóa không chuyển DISABLED. Không có API tạo admin công khai.
- Bootstrap admin đầu tiên bằng [script](../../scripts/bootstrap-admin.sql) với user LOCAL đã verified và chưa có ADMIN assignment nào. Không có mật khẩu admin mặc định.
- Mutation admin yêu cầu reason 1–500 ký tự; audit cùng transaction. Không đưa secret/token vào reason. GET user list dùng page từ 0, size 1–100; email là lọc chính xác.

## Lỗi, lặp và ranh giới giao dịch

Lỗi dùng ProblemDetail `application/problem+json`. Input sai 400; thiếu/sai JWT 401; thiếu quyền 403; user/role/phiên không tồn tại hoặc phiên không thuộc caller 404; trạng thái xung đột/admin cuối cùng 409. OpenAPI mô tả DTO và mã cụ thể. Không trả credential trong lỗi.

| Tình huống | Hành vi / giới hạn |
| --- | --- |
| Register commit rồi mất response | Retry trả 202; cooldown email ngăn gửi liên tục. Completion token đã dùng trả 400; đăng nhập/khôi phục nếu mất response thành công. |
| Refresh lặp hoặc đồng thời | Token một lần; reuse thu hồi cả family kể cả token vừa cấp. Client tuần tự hóa refresh, không retry mù quáng sau timeout. |
| Logout lặp | Refresh token đúng định dạng nhưng không tồn tại/đã thu hồi vẫn 204. |
| Revoke phiên lặp | Phiên đã biết thuộc caller được revoke lại, miễn caller còn phiên hợp lệ. Thu hồi phiên hiện tại khiến request tiếp theo 401. |
| Admin lock/role lặp | Cùng trạng thái/assignment là no-op; không khôi phục token. Tác động thay đổi có audit và guard transaction. |
| Verify/reset confirm lặp | Token đã tiêu thụ trả lỗi, không replay thành công. |
| Request verify/reset | 202 chung cả email không đủ điều kiện/cooldown/lỗi SMTP; không bảo đảm đã gửi. Cooldown 60 giây theo tài khoản/mục đích. |
| SMTP lỗi | API xác nhận đã lưu hàng đợi; worker gửi sau commit và retry đến hết hạn. Lỗi enqueue DB vẫn rollback nghiệp vụ. |
| Quota xác thực | 429 `AUTH_RATE_LIMITED` + `Retry-After`; các alias dùng chung quota theo IP/nhóm. |
| Dependency Profile → Identity lỗi | Fail closed 503; 404 user được coi disabled. Không cache/retry tự động để cấp quyền. |

Đây là transaction cục bộ Identity; không gọi SMTP + DB là ACID xuyên hệ thống. Có hàng đợi SMTP bền vững, payload mã hóa; không có Saga/giao dịch phân tán. Các request đã qua xác thực không được bảo đảm hủy khi revoke đồng thời.

## Contract Identity–Profile và hiệu lực thu hồi

Profile chọn `IDENTITY_AUTH_MODE=basic`, credential riêng `profile-service`, gọi trực tiếp API-45. HTTPS bắt buộc ngoài loopback; Basic không phải OAuth2. Chế độ `client-credentials` cũ được giữ cho mock, không dùng với Identity này; không có `/oauth2/token`.

Access-context: `userId` UUID, `roles` array, `accountEnabled` = ACTIVE và verified, `version` = row_version. Version tăng khi verify/password/state/role thay đổi; không đại diện trạng thái từng phiên. User JWT không gọi được API nội bộ.

Profile cấu hình issuer/JWKS của Identity và audience `tutornet-api`, chấp nhận access token `at+jwt`. Role/trạng thái hiện hành được đọc qua API-45. Identity kiểm tra sid/auth_version; Profile **chưa kiểm tra sid**. Vì vậy logout/đổi mật khẩu có thể để JWT cũ còn dùng tại Profile đến hết TTL 10 phút cộng clock skew consumer (mặc định 60 giây). Không hứa thu hồi phiên tức thì toàn hệ thống.

## Trạng thái tích hợp được kiểm chứng

Build/test Profile đã đạt trong workspace local, nhưng nhánh phát hành này chỉ chứa Identity. Kiểm thử HTTP hai service thật bằng JWT và access-context **chưa hoàn tất**: lần chạy tiếp tục gặp connection refused trước bước kiểm tra JWT. Không coi unit test adapter hoặc 47 checks Identity là bằng chứng end-to-end Identity–Profile.

## Phần chưa triển khai

OAuth/OIDC server; phát `identity.user.created` event tin cậy qua Identity Outbox; production hardening, rate limit toàn hệ thống, vận hành key rotation và deployment production/Gateway. API client-logs là platform có sẵn, không tính vào 45 thao tác này.


## Thay đổi sau đợt 24 API

Các giới hạn trước đây về Google, username và permission động đã được mở rộng theo
[contract bổ sung](remaining-api-contract.md). Các endpoint quản lý tài khoản/phiên
cho phép permission vận hành tương ứng; quản lý role/permission vẫn chỉ ADMIN.
Google-only không có mật khẩu LOCAL; thao tác yêu cầu `currentPassword` không áp dụng
cho Google-only. Không tự tạo mật khẩu hoặc tự ghép user theo email.

Hardening 04/11: reset token hợp lệ xác minh email LOCAL; thay đổi permission giữ phiên
và có hiệu lực ở lần kiểm tra tiếp theo. Xem [ADR 0004](../../../../docs/adr/0004-identity-security-and-delivery-hardening.md).
