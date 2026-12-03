# Tích hợp và các quyết định

## Nguồn yêu cầu

Đối chiếu FormatTutornet (Review, luồng Completed Session → Review), matranphanquyen
(FR-11, mục 4.10), Search Service, Identity SRS và tài liệu Marketplace, Messaging,
Notification, Skill, Subscription. Các chỉ dẫn thao tác trong DOCX là nội dung nguồn,
không thay thế AGENTS.md hay yêu cầu người dùng.

Ma trận quyền nói không sửa/xóa review, cụ thể hơn ghi chú update/delete cũ trong
FormatTutornet; implementation theo ma trận quyền. Người dùng chốt rating 1–5,
HALF_UP hai chữ số và sử dụng outbox template trong cuộc trao đổi ngày 25/11/2026.

## Scheduling: contract đề xuất, chưa nghiệm thu owner

Không có API Scheduling được công bố trong tài liệu cung cấp. Adapter không gán
URL mặc định, không kết nối database service khác. Muốn dùng cần chủ Scheduling chấp nhận:

- GET tới URL đầy đủ cấu hình bằng `REVIEW_ELIGIBILITY_URL`.
- Query `learningRelationshipId=<uuid>`; header Bearer lấy từ secret môi trường
  `REVIEW_ELIGIBILITY_TOKEN` (credential S2S do vận hành cấp, không phải ID từ client).
- 200 JSON:
  ```json
  {
    "learningRelationshipId": "uuid",
    "learnerUserId": "uuid",
    "tutorUserId": "uuid",
    "completedSessionCount": 1
  }
  ```
- Scheduling chịu trách nhiệm xác minh relationship/participants và session COMPLETED hợp lệ,
  không tính session CANCELLED; không từ chối chỉ vì relationship ENDED.
- Service xác minh id khớp, learner đúng caller, learner khác tutor và count > 0.
- Thiếu cấu hình, lỗi HTTP, response không hợp lệ, timeout: 503; không ghi dữ liệu.
  Count bằng 0 hoặc caller không đúng learner: 403.
- Dùng RestClient của template, timeout cấu hình ở `platform.http-client`.
  Không tự động retry request. URL/token là cấu hình tin cậy của deployment.

`HttpReviewEligibilityTest` dùng HTTP server cục bộ thực, kiểm tra request/auth,
serialization và 503/malformed response. Đây là kiểm chứng adapter với stand-in đề xuất,
không chứng minh Scheduling thật đã hỗ trợ endpoint. Không publish mock hay gửi thông báo.

## Identity / consumers

JWT claims tối thiểu: iss, aud, sub UUID, exp; admin mapping từ roles chứa ADMIN.
Cần owner Identity xác nhận claim role; baseline tài liệu còn ghi dự thảo.
Search snapshot topic/version/export chưa được chốt. Không giả vờ đáp ứng draft
search.reputation.v1, không thêm revision table hoặc endpoint export theo suy đoán.
Notification cần chốt handler cho review.created. Events không bao gồm nội dung comment.

## Điều chỉnh bản sao template

- Khôi phục `.mvn/wrapper/maven-wrapper.properties` mà script trên Linux bỏ sót;
  chạy Maven wrapper qua `sh` để hoàn thành formatting.
- Migration optional thực tế đã dùng V100/V200/V300; giữ nguyên. Tài liệu capability map
  cũ ghi V1 không khớp source, đã xác minh migration thực tế qua PostgreSQL.
- Chỉ rõ constructor injection cho ClientLogIngestionService có hai constructor kế thừa.
- Khai báo Jackson 2 mapper cho các component kỹ thuật kế thừa trong ứng dụng Boot 4.
  Bỏ property write-dates-as-timestamps cũ khỏi cấu hình Jackson 3; giữ ISO-8601 cho mapper legacy.
- Thêm starter-restclient để Boot 4 cung cấp RestClient.Builder.
- Chỉ rõ constructor binding cho IdempotencyProperties có constructor phụ kế thừa.
- Cho decoder template lùi lại khi đã có decoder JWT riêng của service, để kiểm tra audience/JWKS.
- Không thay golden template, gateway hoặc infrastructure.

Phân loại: COMPOSE các khả năng template (security, IDs, Clock, ProblemDetail, outbox,
transaction/JDBC); CREATE domain/ports/use case/adapter Review vì template không có nghiệp vụ này.
