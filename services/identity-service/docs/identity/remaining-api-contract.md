# Contract triển khai phần còn lại của 45 API

Phân loại: EXTEND các application port/use case và JDBC adapter của Identity.

- Username là login identifier của Identity: ASCII chữ thường, 3–32 ký tự,
  bắt đầu bằng chữ, tiếp theo chữ/số/underscore; tên hệ thống được giữ riêng.
  Login tiếp tục dùng trường `email`, chấp nhận email hoặc username. Đổi username
  yêu cầu mật khẩu hiện tại và vô hiệu các phiên cũ.
- Đổi email: request nhận `email`, `currentPassword`; confirm nhận `token`;
  resend dùng yêu cầu đang chờ. JWT bắt buộc ở cả ba API. Token gắn user,
  email đích, auth_version; cooldown 60 giây, hạn cấu hình `identity.auth.email-change-ttl` (mặc định 30 phút). Confirm đổi email
  và thu hồi tất cả phiên trong một transaction. Không tự liên kết Google theo email.
- Google login nhận `idToken`; xác minh chữ ký RS256, issuer, audience được
  cấu hình, thời gian và email_verified. Google subject là khóa liên kết.
  Link/unlink yêu cầu JWT và mật khẩu LOCAL hiện tại. Google-only không được
  unlink phương thức đăng nhập cuối cùng. Chưa có Client ID thì Google fail closed.
- DISABLED ngừng truy cập, không xóa dữ liệu/lịch học. Self-disable yêu cầu
  mật khẩu hiện tại; admin disable/enable nhận `reason`. Enable chỉ từ DISABLED,
  không khôi phục phiên cũ. Bảo vệ admin cuối cùng áp dụng cả self-disable.
- Session detail chỉ trả phiên còn hoạt động thuộc user; sessions/others giữ
  family hiện tại. Admin thu hồi một phiên yêu cầu `reason` và kiểm tra owner.
- Role vẫn là ADMIN/TUTOR/LEARNER. Permission catalog của Identity được seed
  qua migration; gán/thu hồi permission dùng `reason`, audit, transaction và
  giữ nguyên phiên của user; quyền được đọc lại từ DB ở thao tác tiếp theo. ADMIN giữ quyền phục hồi
  quản trị; permission quản lý role/permission không được cấp cho role khác.
  Quyền động chỉ có hiệu lực tại Identity; không thay contract access-context của Profile.
- Không bật Outbox/Kafka hoặc provision Profile trong thay đổi này.

## Giới hạn và cách sử dụng

- Cấu hình `IDENTITY_GOOGLE_CLIENT_IDS` bằng danh sách Client ID được phép,
  cách nhau dấu phẩy; không cần Google client secret cho luồng ID token.
- Google JSON API không phải callback GIS form/cookie. Client nhận ID token
  từ Google SDK và POST JSON, không truyền token qua URL. Server không tạo auth cookie.
- Subject đã liên kết được dùng độc lập với email Google hiện tại. Đăng ký Google
  mới chỉ tự xác minh email Gmail hoặc Workspace có `hd`; email bên thứ ba
  cần đăng ký/xác minh LOCAL rồi link, tránh tin quyền sở hữu email cũ.
- Tài khoản Google-only không có mật khẩu LOCAL: không được unlink phương thức
  cuối cùng. Username/email/self-disable hiện yêu cầu mật khẩu LOCAL; Google-only
  có thể được admin disable. Chưa có endpoint bổ sung mật khẩu LOCAL cho Google-only.
- Khi không cấu hình Client ID, Google login/link trả 503 `GOOGLE_UNAVAILABLE`.
  JWT sai trả 401; lỗi lấy khóa Google fail closed. Không tự retry request cấp phiên.
- Danh mục permission gồm `identity.users.read`, `identity.users.status`,
  `identity.sessions.read`, `identity.sessions.revoke`. ADMIN có quyền phục hồi
  cố định; API-43/44 với role ADMIN trả 409. Quyền quản lý role/permission không
  được chuyển cho LEARNER/TUTOR.
- Email được lưu mã hóa cùng transaction với token, gửi sau commit và retry đến khi hết hạn.
  HTTP thành công xác nhận đã tiếp nhận, không xác nhận đã gửi SMTP. Confirm thành công rồi
  mất response: phiên đã thu hồi; login lại bằng email mới để đối chiếu.

Thiết kế xác minh Google dựa trên [tài liệu Google chính thức](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).
Kết quả kiểm thử xem [verification.md](verification.md).
