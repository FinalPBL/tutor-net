# Báo cáo kết quả thực hiện Identity Service — TutorNET

**Ngày cập nhật: 27/10/2026**  
**Phạm vi: `services/identity-service`**

## 1. Mục tiêu và phạm vi

Identity Service chịu trách nhiệm quản lý tài khoản đăng nhập, xác minh email,
mật khẩu, phiên đăng nhập và phân quyền của TutorNET. Service sử dụng PostgreSQL
riêng, không quản lý hồ sơ chuyên môn Tutor/Learner và không truy cập trực tiếp
database của service khác.

Kết quả hiện tại là phần backend và các công cụ chạy, kiểm thử local. Giao diện
đăng ký/đăng nhập và trang xử lý link xác minh email chưa được triển khai.

## 2. Tổng hợp kết quả đạt được

| Hạng mục | Kết quả |
|---|---|
| API đã triển khai code | **45 API** |
| API đã kiểm tra trực tiếp trên stack local | **42 API, 73 HTTP checks đạt** |
| Unit và architecture tests | **207 tests đạt** |
| Integration tests | **42 tests đạt** |
| Tổng kiểm thử tự động trong build gate | **249 tests, không lỗi hoặc bỏ qua** |
| Build gate | `./mvnw -U -B -ntp clean verify` thành công |
| Database local sau migration | **14 bảng** trong schema public |
| Tài liệu và công cụ | OpenAPI, Swagger local, collection Postman, script chạy và smoke test |

Số **42 API** là phạm vi smoke test, không phải số API còn lại sau sửa DB.
Ba API Google **06/19/20** đã có code và integration test bằng token ký với khóa
thử, nhưng chưa kiểm chứng với tài khoản Google thật. Không có API bị loại bỏ
trong đợt đồng bộ database.

## 3. Các chức năng đã thực hiện

### 3.1. Đăng ký và xác minh email

- Tiếp nhận email và mật khẩu, chuẩn hóa email và kiểm tra dữ liệu đầu vào.
- Kiểm tra email trùng; băm mật khẩu bằng BCrypt cost 12 trước khi lưu.
- Tạo người dùng, tài khoản LOCAL, định danh email, credential và gán LEARNER.
- Tạo token xác minh có hạn dùng mặc định 24 giờ; chỉ lưu hash SHA-256 trong DB.
- Gửi link xác minh email; cung cấp API xác nhận và gửi lại email với cooldown.
- Khi xác minh thành công, cập nhật `verified_at`, `updated_at` và đánh dấu token
  đã sử dụng trong cùng transaction.
- Chặn đăng nhập khi email chưa xác minh dù tài khoản có trạng thái ACTIVE.

**Giới hạn hiện tại:** email local được nhận trong Mailpit, chưa gửi đến Gmail
thật. Link đã được tạo nhưng chưa có trang frontend xử lý; kiểm thử xác minh
bằng cách lấy token trong email và gọi API confirm. Đăng ký mặc định LEARNER,
chưa hỗ trợ chọn vai trò hoặc đăng ký bằng số điện thoại.

### 3.2. Đăng nhập, refresh token và đăng xuất

- Đăng nhập bằng email hoặc username và mật khẩu; kiểm tra BCrypt, trạng thái
  ACTIVE và email đã xác minh.
- Ghi thời điểm đăng nhập thành công vào `accounts.last_login_at`.
- Cấp access JWT ký RS256, thời hạn mặc định 10 phút; refresh token ngẫu nhiên
  có hạn tuyệt đối mặc định 30 ngày.
- Trả token gốc qua JSON; chỉ lưu hash refresh token trong DB.
- Refresh token được xoay vòng: token cũ chuyển `consumed = true`, token mới
  được tạo cùng family trong một transaction.
- Phát hiện dùng lại token đã consumed và thu hồi toàn bộ family. Việc thu hồi
  vẫn được commit khi API trả lỗi reuse.
- Kiểm tra `auth_version`, trạng thái thu hồi và hạn dùng; khóa hàng users và
  đọc lại token để xử lý cạnh tranh.
- Đăng xuất thu hồi family; refresh không kéo dài hạn tuyệt đối của phiên.

**Giới hạn hiện tại:** chưa triển khai lưu token bằng HttpOnly Cookie hoặc cơ
chế lưu token ở frontend. Hai request refresh đồng thời hoặc retry token cũ sau
mất response có thể kích hoạt thu hồi family; client cần phối hợp request refresh.

### 3.3. Bảo mật tài khoản và định danh

- Yêu cầu và xác nhận đặt lại mật khẩu bằng token có hạn, dùng một lần.
- Đổi mật khẩu bằng mật khẩu hiện tại; đổi/reset mật khẩu tăng `auth_version`
  và vô hiệu các phiên cũ.
- Kiểm tra khả dụng, đặt/đổi username và dùng username để đăng nhập.
- Yêu cầu, gửi lại và xác nhận đổi email; chỉ thay email sau khi xác minh.
- Xem các phương thức đăng nhập đã liên kết.
- Triển khai đăng nhập, liên kết và gỡ liên kết Google; chưa kiểm thử với Google thật.

### 3.4. Quản lý phiên đăng nhập

- Xem danh sách và chi tiết phiên của bản thân.
- Thu hồi một phiên, các phiên khác hoặc tất cả phiên.
- Kiểm tra quyền sở hữu trước khi cho xem/thu hồi phiên.
- Admin có thể xem và thu hồi phiên của người dùng theo quyền tương ứng.
- Không trả token gốc hoặc token hash trong API danh sách phiên.

### 3.5. Quản trị tài khoản và phân quyền

- Người dùng có thể tự vô hiệu hóa tài khoản.
- Admin xem danh sách/chi tiết, khóa/mở khóa và disable/enable tài khoản.
- Quản lý gán/thu hồi role ADMIN, TUTOR, LEARNER và permission vận hành.
- Kiểm tra quyền từ database và ghi audit cho các thao tác bảo mật/quản trị tương ứng.
- Bảo vệ admin hoạt động cuối cùng khi có thao tác đồng thời.
- Có script bootstrap admin đầu tiên từ tài khoản LOCAL đã xác minh; không có
  mật khẩu admin mặc định.

### 3.6. Tích hợp và tài liệu API

- Cung cấp access-context cho Profile bằng Basic credential riêng của service.
- Không cho JWT người dùng gọi API nội bộ dành cho service.
- Cung cấp JWKS công khai tại `/.well-known/jwks.json`.
- Có OpenAPI, Swagger local và collection Postman để kiểm tra API.

API access-context đã được kiểm thử ở phía Identity; chưa có bằng chứng hoàn tất
luồng end-to-end Identity–Profile. Chưa phát sự kiện tự động tạo Profile.

## 4. Phạm vi 45 API đã triển khai

| Nhóm | API ID | Nội dung |
|---|---|---|
| Xác thực cơ bản | 01–08, 11 | Health, đăng ký, xác minh/gửi lại email, login LOCAL/Google, refresh, logout, thông tin người dùng |
| Mật khẩu và email | 09–10, 12, 15–17 | Quên/reset/đổi mật khẩu, yêu cầu/xác nhận/gửi lại đổi email |
| Username | 13–14 | Kiểm tra và đổi username |
| Tài khoản liên kết | 18–20 | Xem, liên kết và gỡ Google |
| Phiên cá nhân | 21–25 | Xem và thu hồi phiên |
| Quản trị tài khoản | 26–35 | Tự disable, quản trị trạng thái tài khoản và phiên |
| Phân quyền | 36–44 | Danh mục và gán/thu hồi role, permission |
| Tích hợp service | 45 | Access-context cho Profile |

Method/path và request/response cụ thể được giữ tại
[API inventory](docs/identity/api-identify.md) và [OpenAPI](docs/identity/openapi.yaml).
Các route alias tương thích và JWKS không được tính thành API mới trong tổng 45.

## 5. Cách tổ chức triển khai

Luồng xử lý chính:

```text
Controller → Application port / Use case → Persistence adapter → PostgreSQL
```

Controller tiếp nhận và kiểm tra cấu trúc request. Use case xử lý nghiệp vụ qua
các port; adapter JDBC thực hiện đọc/ghi database. Domain giữ độc lập với
Spring/JPA. TransactionInterceptor bọc application port để bảo đảm tính nhất quán
của các thao tác nhiều bước.

Service tái sử dụng Clock, IdGenerator, DataSource, transaction manager và cơ chế
ProblemDetail của nền tảng. Flyway quản lý migration. Các thao tác quản trị dùng
transaction advisory lock PostgreSQL để bảo vệ admin cuối cùng; ứng dụng và
script bootstrap dùng cùng khóa.

## 6. Kết quả điều chỉnh database theo ERD

### 6.1. Cấu trúc sau điều chỉnh

| Nhóm | Bảng |
|---|---|
| Tài khoản | users, accounts, account_identifiers, password_credentials |
| Phân quyền | roles, permissions, user_roles, role_permissions |
| Bốn bảng giữ nguyên theo yêu cầu | identity_refresh_tokens, identity_action_tokens, identity_email_changes, identity_security_audit |
| Hạ tầng | outbox_events, flyway_schema_history |

### 6.2. Những thay đổi đã thực hiện

| Thay đổi | Kết quả |
|---|---|
| users.auth_version | Chuyển thành BIGINT; Java xử lý bằng long |
| users.status | Bổ sung index |
| accounts | Thêm last_login_at; bỏ unique(user_id,provider) ngoài hình |
| account_identifiers | Thêm updated_at; chỉnh độ dài identifier_type |
| password_credentials | password_hash lên VARCHAR(512), password_algorithm lên VARCHAR(64) |
| roles, permissions | Chỉnh độ dài theo hình; permissions bổ sung updated_at |
| user_roles | Đổi assigned_at thành granted_at |
| role_permissions | Bổ sung granted_at |
| identity_admin_guard | Thay bằng transaction advisory lock, cập nhật script bootstrap |
| outbox_events | Tạo bảng theo ERD, payload JSONB và metadata sự kiện |

Các thay đổi được thực hiện bằng **V16/V17**, không sửa checksum V10–V15 đã chạy.
Đã cập nhật code INSERT/UPDATE tương ứng, sao lưu trước khi nâng cấp local và
kiểm tra dữ liệu bốn bảng token/audit không thay đổi sau migration.

`outbox_events` hiện **chỉ có schema**, chưa có nghiệp vụ enqueue hoặc publisher
Kafka. Migration được bật riêng qua `identity.outbox.schema-enabled`; không bật
Outbox kế thừa vốn dùng bảng `platform_outbox_event` khác ERD.

Timestamp lịch sử thiếu được backfill theo quy tắc có ghi nhận, không coi là lịch
sử khôi phục đầy đủ; last_login_at cũ để NULL. Các chi tiết CHECK/default/ON DELETE
không thể xác định từ hình được giữ như hiện có. Ba độ dài bị cắt trong ảnh được
giữ ở 320/320/255 như tài liệu reference. Các cột version của token vẫn INTEGER
theo yêu cầu giữ bốn bảng, nên chưa hỗ trợ token version vượt giới hạn INTEGER.

Chi tiết tại [báo cáo đồng bộ ERD](docs/identity/erd-business-alignment.md).

## 7. Kết quả kiểm tra ảnh hưởng tới API

Đợt kiểm tra ngày **27/10/2026** sau V16/V17:

| Kiểm tra | Kết quả |
|---|---|
| Maven clean verify | BUILD SUCCESS |
| Unit/architecture | 207 tests, 0 failures/errors/skipped |
| Integration | 42 tests, 0 failures/errors/skipped |
| Smoke trên ứng dụng thật + PostgreSQL + Mailpit | 42 API, 73 HTTP checks đạt |
| Google 06/19/20 | Test bằng khóa thử; chưa kiểm chứng tài khoản Google thật |
| So sánh schema và migration | Kiểm tra nâng V15 có dữ liệu lên V17, cột chín bảng và bốn bảng được giữ nguyên |

Chưa phát hiện hồi quy trong các kịch bản đã chạy: đăng ký/xác minh, đăng nhập,
refresh/replay, đổi/reset mật khẩu, username/đổi email, quản lý phiên, quyền và
bảo vệ admin cuối cùng khi đồng thời. HTTP method/path và JSON được giữ nguyên.

Lượt smoke đầu gặp 503 MAIL_UNAVAILABLE. Sau khi build hoàn tất và khởi động lại
JAR mới, toàn bộ smoke đạt. Chưa đủ bằng chứng để khẳng định nguyên nhân SMTP gốc;
không quy kết lỗi này do migration. Chi tiết tại
[báo cáo kiểm chứng](docs/identity/verification.md).

**App cũ không tương thích schema mới** do đổi granted_at và cơ chế khóa quản trị.
Phải dừng bản cũ trước khi nâng cấp và chạy JAR mới; không clean/build trên đường
dẫn JAR mà app đang sử dụng. Kết quả test không đồng nghĩa đã bao phủ mọi nhánh lỗi
hoặc đã hoàn tất kiểm chứng production.

## 8. Các phần chưa hoàn thành hoặc chưa kiểm chứng

| Hạng mục | Trạng thái còn lại |
|---|---|
| Google thật | Cấu hình Client ID và kiểm thử login/link/unlink với tài khoản thật |
| Frontend | Trang đăng ký/đăng nhập và trang xử lý link xác minh email chưa triển khai |
| Gửi email thật | Local dùng Mailpit; SMTP bên ngoài chưa được kiểm chứng |
| Đăng ký mở rộng | Chưa chọn role khi đăng ký, chưa đăng ký/đăng nhập bằng số điện thoại |
| Lưu token phía client | Chưa triển khai HttpOnly Cookie hoặc frontend token storage |
| Outbox | Chưa enqueue/publish sự kiện hoặc xác nhận delivery guarantee |
| Tích hợp hệ thống | Chưa xác nhận E2E Identity–Profile/Gateway/frontend và tự provision Profile |
| Production | Chưa xác nhận rate limit auth, quy trình xoay khóa, load test hoặc security audit production |
| Image bảo mật | Kết quả Docker/Trivy lịch sử chưa đại diện JAR mới nếu chưa build/scan lại |

## 9. Tài liệu và cách xem kết quả

| Nội dung | Đường dẫn |
|---|---|
| Hướng dẫn chạy và kiểm thử local | [local-runtime.md](docs/identity/local-runtime.md) |
| Chi tiết hành vi xác thực | [authentication.md](docs/identity/authentication.md) |
| Danh sách API | [api-identify.md](docs/identity/api-identify.md) |
| API contract | [openapi.yaml](docs/identity/openapi.yaml) |
| Collection Postman | [identity-45.postman_collection.json](postman/identity-45.postman_collection.json) |
| Kết quả kiểm chứng | [verification.md](docs/identity/verification.md) |
| Điều chỉnh ERD | [erd-business-alignment.md](docs/identity/erd-business-alignment.md) |

Khi stack local đang chạy, xem Swagger tại
http://localhost:8081/swagger-ui/index.html và email thử tại http://localhost:58025.
PostgreSQL local dùng cổng 55435, database/user `identity_local`; password lấy từ
`.local/runtime.env`. Không đưa credential, private key hoặc report chứa dữ liệu
runtime lên Git. Script smoke tạo dữ liệu thử và thay đổi quyền/phiên, chỉ chạy
trong môi trường kiểm thử.
