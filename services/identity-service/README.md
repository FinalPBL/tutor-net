# TutorNET Identity Service

Identity Service đã triển khai **24 API** cho xác thực tài khoản LOCAL, bảo mật tài khoản,
quản lý phiên, quản trị người dùng, phân quyền và cung cấp access-context cho Profile.

## Chức năng đã thực hiện

| Nhóm | API | Chức năng |
| --- | --- | --- |
| Authentication Core | 01, 02, 03, 04, 05, 07, 08, 11 | Health check, đăng ký, xác minh/gửi lại email xác minh, đăng nhập, refresh token, đăng xuất và lấy thông tin người dùng hiện tại |
| Account Security | 09, 10, 12 | Yêu cầu đặt lại mật khẩu, xác nhận đặt lại và đổi mật khẩu khi đang đăng nhập |
| Session Management | 21, 23, 25 | Liệt kê phiên đang hoạt động, thu hồi một phiên hoặc toàn bộ phiên của bản thân |
| Service Integration | 45 | API nội bộ trả userId, roles, accountEnabled và version; xác thực bằng credential riêng của Profile |
| Admin Management | 27, 28, 29, 30, 35 | Danh sách/chi tiết người dùng, khóa/mở khóa và thu hồi toàn bộ phiên của người dùng |
| RBAC Management | 36, 39, 40, 41 | Xem danh mục role, xem role của người dùng, gán và thu hồi role |

Danh sách method/path, request, response và quyền truy cập được mô tả trong
[API đã triển khai](docs/identity/api-identify.md) và [OpenAPI](docs/identity/openapi.yaml).
Các route auth cũ được giữ làm alias tương thích. Endpoint `/.well-known/jwks.json`
cung cấp khóa RSA công khai, nằm ngoài danh sách 24 API.

## Bảo mật và xử lý nghiệp vụ đã có

- Đăng ký mặc định gán LEARNER; đăng nhập yêu cầu email đã xác minh và tài khoản ACTIVE.
- Mật khẩu được chuẩn hóa NFC, kiểm tra chính sách và băm bằng BCrypt cost 12.
- Access JWT ký RS256, thời hạn mặc định 10 phút; refresh token lưu dưới dạng hash.
- Refresh token được xoay vòng và phát hiện sử dụng lại; reuse thu hồi cả session family.
- Email xác minh và reset dùng token một lần, có thời hạn và cooldown gửi lại.
- Đổi/reset mật khẩu vô hiệu các phiên cũ; Identity kiểm tra phiên và auth_version khi xác thực request.
- Quản lý phiên kiểm tra quyền sở hữu, không trả token hoặc hash cho client.
- Admin được kiểm tra theo quyền hiện hành trong DB; thao tác quản trị có lý do và audit.
- Role cố định ADMIN/TUTOR/LEARNER; bảo vệ admin hoạt động cuối cùng cả khi thao tác đồng thời.
- Thay đổi role/trạng thái vô hiệu token cũ; mở khóa không khôi phục phiên đã thu hồi.
- Có script bootstrap admin đầu tiên từ tài khoản LOCAL đã xác minh, không có mật khẩu admin mặc định.
- API access-context dùng Basic credential riêng `profile-service`; user JWT không được phép gọi API này.
- Response lỗi dùng ProblemDetail; token response có header chống cache.

## Kiến trúc và dữ liệu đã triển khai

- Controller gọi application port/use case; domain thuần Java; JDBC adapter truy cập PostgreSQL riêng của Identity.
- Các thay đổi nghiệp vụ và audit dùng transaction cục bộ.
- Tái sử dụng Clock, IdGenerator, DataSource và cơ chế xử lý lỗi của nền tảng.
- Flyway quản lý schema tài khoản, role, refresh/action token và audit trong service.
- Gửi email xác minh/reset qua SMTP; có Mailpit và PostgreSQL riêng cho môi trường local.

## Đóng gói và kiểm chứng đã đạt

- Maven `clean verify`: **205 unit/architecture tests + 30 integration tests**, không failure/error/skipped.
- Smoke test trên Identity thật: **24/24 API, 47 HTTP checks**, sử dụng PostgreSQL và SMTP Mailpit.
- Test bao phủ authentication, JWT, refresh/replay, thu hồi phiên, quyền admin, ownership,
  bảo vệ admin cuối cùng khi đồng thời, migration và lỗi SMTP.
- Spotless, ArchUnit và JaCoCo gate đạt.
- Docker image build thành công, dùng Java 21 distroless và chạy bằng user non-root.
- Ảnh Identity đã qua Trivy local với gate HIGH/CRITICAL, `ignore-unfixed` và danh sách
  ngoại lệ hiện có của repository.

Các kết quả trên xác nhận Identity độc lập; API-45 đã được kiểm thử tại provider,
không phải bằng chứng hoàn tất luồng end-to-end Identity–Profile.
Chi tiết bằng chứng nằm trong [verification.md](docs/identity/verification.md).

## Chạy và sử dụng

- [Hướng dẫn chạy local, cấu hình và smoke test](docs/identity/local-runtime.md).
- [Hành vi xác thực](docs/identity/authentication.md).
- [Quyết định quản lý tài khoản và contract access-context](../../docs/adr/0003-identity-account-management-and-profile-access.md).

Yêu cầu Java 21+, PostgreSQL riêng và SMTP. Authentication mặc định tắt;
bật bằng `IDENTITY_AUTH_ENABLED=true` và cấu hình khóa RSA, issuer/audience.
API nội bộ được bật riêng bằng `IDENTITY_INTEGRATION_ENABLED=true`.
Không đưa credential, private key hoặc thư mục `.local` vào Git.
