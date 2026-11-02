# Chạy Identity local

Yêu cầu Java 21+, Docker Compose, Python 3 với package `bcrypt`, OpenSSL.
Chạy từ `services/identity-service`:

```bash
python3 scripts/prepare-local.py
docker compose --env-file .local/runtime.env -f compose.local.yaml up -d --wait
./mvnw -B -ntp clean verify
bash scripts/run-local.sh
```

Dừng ứng dụng Identity đang chạy trước khi `clean verify` để không thay/xóa JAR
đang được tiến trình Java sử dụng. Sau build, khởi động lại bằng `run-local.sh`.

`prepare-local.py` không ghi đè cấu hình đã có. Khi khởi động lại, bỏ bước này.
Chạy app trong terminal riêng; dừng bằng Ctrl+C. Dependencies dừng bằng
`docker compose --env-file .local/runtime.env -f compose.local.yaml stop`.
Giữ volume PostgreSQL để bảo toàn dữ liệu.

| Thành phần | Địa chỉ local |
| --- | --- |
| Identity | http://localhost:8081 |
| Health | http://localhost:8081/actuator/health |
| Swagger UI | http://localhost:8081/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8081/v3/api-docs |
| Mailpit UI | http://localhost:58025 |
| SMTP test sink | localhost:51025 |
| PostgreSQL Identity | localhost:55435 |

Các cổng chỉ bind loopback. Mailpit nhận email thử, không gửi tới mailbox thật.

`run-local.sh` bật profile `local-docs` để sử dụng Swagger. Mặc định khi không
bật profile này, tài liệu vẫn tắt. Swagger không bỏ qua xác thực của API.
Đăng ký, xác minh email bằng token trong Mailpit rồi đăng nhập; sao chép
`accessToken` vào **Authorize → bearerAuth** (không thêm tiền tố `Bearer`).
API admin cần token của ADMIN. API access-context dùng **serviceBasic** với
credential riêng của `profile-service`, không dùng JWT người dùng.
Trong Postman, chọn **Import**, nhập URL OpenAPI JSON ở trên để tạo collection.
Không chia sẻ token hoặc credential local trong collection.

Link email trỏ tới frontend chưa được cung cấp; lấy token từ fragment của link
và POST đến API confirm nếu kiểm thử thủ công.

```bash
python3 scripts/smoke-local.py
```

Script tạo user thử và chỉ bootstrap admin đầu tiên khi chưa có credential local.
Bootstrap yêu cầu user active, verified và DB chưa có ADMIN assignment. Credential
admin lưu trong `.local/smoke-credentials.json` quyền 0600; không đưa lên Git.
Report lưu `.local/smoke-report.json`. Lần đầu gồm 47 HTTP checks; chạy lại dùng
admin đã có nên có 44 checks, vẫn phủ 24 API. Không coi số lượt HTTP là số test
bao phủ mọi nhánh lỗi.

`.local/runtime.env` chứa secret/password local; private key nằm `.local/keys`.
Không đưa các file này, log, report có dữ liệu runtime hoặc hai file API hậu tố
`local` vào commit. `.env.example` chỉ là mẫu cấu hình.

API-45 dùng credential `profile-service` được tạo trong runtime.env; raw secret
chỉ dành cho consumer, Identity cấu hình BCrypt hash. Phía Profile phải cấu hình
Basic mode, issuer/JWKS Identity và audience `tutornet-api` như ADR 0003. Profile
không thuộc nhánh Identity này; script `smoke-profile-local.py` cần workspace có
Profile, stack và runner tương ứng. Script đó chưa có kết quả end-to-end đạt.

Đây là cấu hình local được phép, không phải deployment production.

## Kiểm thử phần mở rộng 45 API

```bash
python3 scripts/smoke-remaining-local.py
```

Script chạy lại 24 API cũ và 18 API bổ sung không cần Google, tạo tài khoản test
và thực hiện thay đổi quyền/phiên trong DB local. Chỉ dùng stack thử nghiệm.
Google 06/19/20 cần Client ID trong `IDENTITY_GOOGLE_CLIENT_IDS` và ID token thật;
không đưa ID token hoặc credential vào Git. Chi tiết request trong
[OpenAPI](openapi.yaml) và [contract bổ sung](remaining-api-contract.md).

Email đổi địa chỉ lấy token từ Mailpit, POST cùng JWT vào
`/api/v1/users/me/email-changes/confirm`; frontend xử lý link chưa nằm trong phạm vi này.
