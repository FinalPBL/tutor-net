# Kiểm thử Become a Tutor

Cần Java 21, Maven, Docker Desktop, Node.js 22, Microsoft Edge và Python có
cryptography. Build Identity, Profile và API Gateway bằng Maven tại từng thư mục.

    mvn -B -ntp -DskipTests package

Tại gốc repo, bật các container và ba service của môi trường Become a Tutor.

    docker compose -p tutornet-identity-become-tutor -f integration-tests/identity-profile-e2e/compose.yaml -f integration-tests/become-tutor-e2e/compose.override.yaml up -d --wait --wait-timeout 150
    python integration-tests/become-tutor-e2e/start.py

Trong frontend/web, cài dependencies và chạy Vite qua Gateway này.

    npm ci
    $env:VITE_API_URL='http://127.0.0.1:48589'
    npm run dev -- --host 127.0.0.1 --port 45174 --strictPort

Tại gốc repo, chạy bài Edge headless. Có thể đặt EDGE_BIN nếu Edge nằm ngoài
đường dẫn mặc định trên Windows.

    node integration-tests/become-tutor-e2e/browser.mjs

Bài test đăng ký hai tài khoản thử và dùng Mailpit để xác minh email. Tài khoản
xét duyệt được cấp ADMIN trong database test rồi gửi quyết định qua Gateway.
Learner tạo hồ sơ nháp, tải chứng chỉ lên MinIO, nộp, sửa sau từ chối và nộp lại.
Sau khi duyệt, bài test kiểm tra Kafka cập nhật role, Web làm mới phiên hiện có
và mở hồ sơ ở Tutor mode. Kafka, PostgreSQL, MinIO, Redis, Mailpit và các port
trong bộ chạy này dành riêng cho kịch bản Become a Tutor.
