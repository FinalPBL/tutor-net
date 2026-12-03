# Luồng social qua trình duyệt

Bộ kiểm thử chạy Profile, Social Content, Social Graph và Feed cùng Identity và API Gateway. Docker cung cấp PostgreSQL, Kafka, Redis, MinIO, Mailpit và Neo4j. Messaging và Notification cùng khởi động để kiểm tra API có xác thực.

## Chạy local

Yêu cầu Java 21, Maven, Docker Desktop, Node.js 22, Microsoft Edge và Python có cryptography. Trỏ JAVA_HOME tới thư mục JDK thật trên Windows.

1. Build các service identity, profile, feed, social-content, social-graph, messaging, notification và gateway bằng `mvn -B -ntp -DskipTests package` tại từng thư mục.
2. Từ gốc repo, chạy lệnh Compose bên dưới. Mỗi service dùng database riêng.
3. Chạy `python integration-tests/social-main-e2e/start.py` và chờ các service sẵn sàng.
4. Trong frontend/web, dùng `npm ci`. Đặt `VITE_SOCIAL_API_ENABLED=true` và `VITE_API_URL=http://127.0.0.1:18589`, rồi chạy `npm run dev -- --host 127.0.0.1 --port 15174 --strictPort`.
5. Từ gốc repo, chạy `node integration-tests/social-main-e2e/browser.mjs`.

```powershell
docker compose --project-directory integration-tests/social-main-e2e -p tutornet-social-main -f integration-tests/identity-profile-e2e/compose.yaml -f integration-tests/social-main-e2e/compose.override.yaml up -d --wait --wait-timeout 150
```

Tài khoản chạy test đăng ký, xác minh email và đăng nhập qua Identity. Mailpit giữ thư xác minh trên máy. Vai trò Tutor được cấp cho tài khoản test trong database Identity local. Feed dùng JWT máy có scope profile.feed-author.read, ký bằng khóa của Identity local trong lần chạy. Gateway dùng profile local-test. Runtime này bind loopback.

Bài kiểm thử dùng hai phiên trình duyệt để so sánh thứ tự bài trước và sau follow, kiểm tra avatar trên Profile và Feed, kiểm tra ảnh thay thế sau reload và kiểm tra localStorage. Messaging kiểm tra API danh sách hội thoại và Notification kiểm tra API danh sách thông báo. Luồng mở chat theo Social Graph và gửi thông báo follow cần tích hợp riêng.


Để chạy luồng qua API Gateway riêng, dùng `node integration-tests/social-main-e2e/browser.mjs --api-only`. JWT máy của Feed trong môi trường này có hạn hai giờ. Khi cần chạy lại sau khoảng thời gian đó, dừng tiến trình Feed local rồi chạy `python integration-tests/social-main-e2e/start.py feed` để dùng lại khóa Identity của phiên hiện tại và cấp JWT máy mới.

## Kết quả nghiệm thu local ngày 03/12/2026

- API qua Gateway pass với Identity và Kafka thật. Đã đối chiếu dữ liệu ảnh MinIO sau upload và thay avatar, dữ liệu tác giả trên bài đầu tiên, follow và unfollow.
- Hai phiên Edge pass. Tutor sửa tên và upload avatar trước bài đầu tiên. Learner thấy đúng thẻ và avatar, kiểm tra thứ tự trước/sau follow, thấy ảnh thay thế từ phiên kia sau reload, rồi bỏ follow. Bài test kiểm tra ảnh và URL avatar vắng trong localStorage.
- Neo4j nhận follow một chiều, kết nối hai chiều và xóa kết nối khi một bên unfollow, giữ chiều theo dõi còn lại.
- Messaging và Notification trả kết quả cho API danh sách với token Identity thật. Bộ test không gửi tin nhắn theo quan hệ Social Graph hoặc phát thông báo follow.
- Ba bộ test FE account-mode, home-feed-actions và profile-integration có tổng cộng 58 bài pass.

## Kiểm tra tương tác và gợi ý trên Web

Từ gốc checkout, chạy lệnh sau khi các service và Web đã sẵn sàng.

    node integration-tests/social-main-e2e/browser.mjs --core-only

Kịch bản dùng ba tài khoản mới qua Mailpit, kiểm tra Like và bỏ Like sau khi tải lại,
bình luận qua hai phiên Edge, mở đúng hồ sơ Tutor và Learner từ tên hoặc ảnh, từ chối
hồ sơ chưa đủ điều kiện hiển thị, và gợi ý theo hai bước follow. Kịch bản kiểm tra cả
trường hợp người được gợi ý đã được follow và trường hợp mất trung gian duy nhất.
Chế độ này kiểm tra lại luồng chính của bốn service và bỏ qua bước đọc API Messaging
và Notification.

## Gửi xác minh đến Gmail trên local

Dùng một tài khoản Gmail gửi thư. Bật xác minh hai bước và tạo Google App Password cho tài khoản gửi. Trong PowerShell, chạy từ thư mục gốc checkout đã khởi động runtime:

    & "$env:LOCALAPPDATA\TutorNet\social-main-gmail\Scripts\python.exe" integration-tests/social-main-e2e/start.py identity --gmail

Nhập địa chỉ Gmail gửi thư và App Password ở ô nhập ẩn. Runner thử xác thực SMTP trước khi khởi động lại riêng Identity, giữ khóa ký và dữ liệu của phiên local. App Password chỉ được truyền cho tiến trình Identity. Email mới dùng trang xác minh của Web local. Mở thư và bấm xác minh trên cùng máy đang chạy Web.

Bộ kiểm thử tự động dùng Mailpit. Quay lại Mailpit bằng cách dừng tiến trình Identity local rồi chạy start.py identity.
