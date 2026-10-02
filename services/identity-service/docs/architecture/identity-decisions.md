# Quyết định riêng của identity

- Giữ domain/JPA chung và Hibernate `GenerationType.UUID` theo yêu cầu chủ service.
- Application dùng port; adapter giữ Spring Data/BCrypt. Domain không import application.
- `CleanArchitectureTest` vẫn kiểm tra dependency boundary, chỉ cho JPA mapping,
  Hibernate timestamp annotation và join `Persistable` theo ngoại lệ của identity.
- Dùng lại platform Clock, context, bảo mật và xử lý lỗi. Các capability tùy chọn
  vẫn tắt; không chép thêm platform từ project standalone.
- Flyway chạy identity V1–V3 nguyên nội dung, không chạy đồng thời core V1 của template.
  Database đã chạy core V1 cần kế hoạch chuyển riêng; không tự repair/reset/baseline.
- Do template vẫn dùng Jackson 2, thêm module tương thích của Boot 4 và cấu hình
  `spring.jackson2`; thêm starter RestClient riêng. Sửa constructor wiring để
  service khởi động đầy đủ trên Boot 4. Sau này có thể chuyển platform sang Jackson 3.
- Chưa chốt dùng IdP hay tự cấp token; chưa thêm API xác thực hoặc JWT.

- Đăng ký tạo email chưa xác minh; kiểm tra đăng nhập chỉ thành công sau khi email
  được xác minh và User ACTIVE. Use case trả ID, chưa cấp token hoặc có HTTP API.
