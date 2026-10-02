# Identity Service

## 1. Những việc đã làm

- Đã chuyển code identity vào bộ khung service của team, dùng Java 21 và Spring Boot 4.1.1.
- Đã có model, repository và migration cho User, Account, Identifier, Password, Role và Permission.
- Đã có luồng đăng ký email/mật khẩu và kiểm tra đăng nhập qua port/adapter; mật khẩu dùng BCrypt.
- Email mới phải được xác minh và User phải ACTIVE mới đăng nhập được.
- Đã dùng lại Clock, bảo mật, xử lý lỗi và log truy vết từ template; Outbox/Inbox vẫn tắt.
- Giữ domain/JPA chung và Hibernate sinh UUID theo quyết định hiện tại.
- Đã thêm CI riêng cho identity với PostgreSQL và các kiểm tra build.

## 2. Những việc chưa làm

- Chưa có API đăng ký/đăng nhập, luồng xác minh email hoặc API phân quyền.
- Chưa có refresh token, OTP, reset mật khẩu và quản lý phiên.
- Chưa chốt IdP hay cơ chế tự cấp token; chưa tích hợp service khác hoặc triển khai.

Chi tiết kỹ thuật: [quyết định identity](docs/architecture/identity-decisions.md).
