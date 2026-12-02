# TutorNET Search Service

Tìm Tutor cho Learner và Opportunity đang mở cho Tutor. API đọc Elasticsearch;
PostgreSQL chỉ lưu tiến độ rebuild. Dữ liệu gốc do các service nguồn sở hữu.

Bản này triển khai Search với **snapshot nguồn dự thảo và Postman simulation** theo
phạm vi đã được người dùng chấp thuận. Việc nối producer/export và credential thật
được theo dõi riêng trong [PLAN.md](PLAN.md), chưa được coi là đã tích hợp hệ thống.

| Tài liệu | Nội dung |
|---|---|
| [PLAN.md](PLAN.md) | Checklist từng mốc, tiến độ và các gap |
| [Contract chia sẻ](../../contracts/openapi/search-service/README.md) / [OpenAPI](../../contracts/openapi/search-service/search-service-v1.yaml) | Contract v1 draft cho nhóm review, đối chiếu 5 DOCX; bản local được đồng bộ |
| [Quyết định thiết kế](docs/search/design-decisions.md) | Semantics filter, stores, concurrency, capability |
| [Contract nguồn](docs/search/integration-contracts.md) | Event, snapshot/export, chế độ Profile compatibility |
| [Runbook](docs/search/runbook.md) | Rebuild, recovery, DLT, cấu hình và giới hạn |
| [Verification](docs/search/verification.md) | Lệnh đã chạy, bằng chứng và mức kiểm chứng |
| [Postman](postman/README.md) | Request, ví dụ và dependency simulation |

Đã đối chiếu nhánh Profile/Skill/Marketplace ngày 25/11/2026: tái sử dụng Profile
notification adapter, bổ sung Skill notification adapter (mặc định tắt). Marketplace
còn thiếu contract lifecycle/export và semantics để nối đầy đủ; xem
[branch audit và gap cụ thể](docs/search/integration-contracts.md#branch-audit--2026-11-25).
Đây là tương thích với code nguồn đã đọc, chưa phải E2E với owner triển khai thật.

## API

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/search/tutors` | JWT có role `LEARNER` |
| `GET /api/v1/search/opportunities` | JWT có role `TUTOR` |
| `POST /internal/v1/search/index-rebuilds` | Scope `search.rebuild` và `client_id` trong allowlist |
| `GET /internal/v1/search/index-rebuilds[/{id}]` | Cùng quyền vận hành |

Tutor có đủ 7 nhóm filter: môn, lớp, khu vực giảng dạy, hình thức, lịch, giá và điểm
đánh giá. AND giữa các nhóm, OR trong danh sách ID lặp. Subject/Grade, rate và cửa sổ
thời gian được match trong cùng phần tử. Giá bao gồm biên và bắt buộc đúng tiền tệ,
đơn vị; lịch phải chứa trọn khoảng yêu cầu. Unrated không khớp `minRating`.

Response `{items, page, size, hasNext}` có ID để client mở detail tại owner. Phân
trang bắt đầu ở 0, size 1–100, tối đa cửa sổ 10.000. Sort mặc định ID tăng dần;
Tutor hỗ trợ `price_asc`, `price_desc`, `rating_desc`; Opportunity hỗ trợ `newest`.
Các trang phản ánh dữ liệu tại thời điểm đọc. Không có snapshot pagination hoặc
ranking trọng số. Tham số lạ, scalar lặp, giá/range sai trả `400`.

## Chạy và kiểm tra

Yêu cầu JDK 21 trở lên, Docker và Postman CLI (đã kiểm thử với 1.76.0). Từ thư mục này:

```bash
bash ./mvnw -U -B -ntp clean verify
```

Gate chạy unit/ArchUnit, migration và runtime integration tests, Spotless, JaCoCo
ngưỡng 60% và SBOM. Search integration tự khởi tạo PostgreSQL 18, Elasticsearch
9.1.5, Kafka 4.1.0 bằng Testcontainers; API nguồn dùng local Postman simulation.
JWT test dùng khóa tạm do Search tests tạo. Không cần khởi động hoặc sửa Identity.
Postman smoke chạy trên API Search thật trong cùng integration test.

Để chạy ứng dụng ngoài test, cung cấp PostgreSQL riêng cho Search, Elasticsearch,
JWT issuer/JWKS/audience và Kafka nếu bật consumer. Dùng [.env.example](.env.example)
làm danh sách cấu hình; Spring Boot không tự nạp file `.env`. Export qua shell hoặc
cấu hình trong IDE rồi chạy:

```bash
bash ./mvnw spring-boot:run
```

Mặc định `SEARCH_ENABLED=false`, security fallback `DENY_ALL`, các capability tùy
chọn đều tắt. Khi bật Search, phải cấu hình auth đầy đủ. Query không cần gọi source
API; full rebuild cần URL export cho tất cả owner của loại index tương ứng.
Xem runbook trước khi bật Kafka hoặc dùng Profile compatibility mode.

## Sở hữu và cấu trúc

Domain chỉ chứa public projection, tiêu chí tìm kiếm và trạng thái job. Application
ports/use cases điều phối query, merge fragment và rebuild. Adapters kết nối HTTP,
Kafka, Elasticsearch và PostgreSQL; wiring/security nằm trong `infrastructure`.
Không có entity/database dùng chung với owner và không xử lý Offer/Accept trong Search.

Service được tạo bằng `scripts/create-service.ps1 -Name search-service -Package
com.tutornet.search`, kế thừa baseline đã verify. Các tài liệu nền tảng nằm tại
[docs/00-start-here](docs/00-start-here/README.md); đọc [AGENTS.md](AGENTS.md) trước
khi sửa code. Chưa có triển khai production hoặc route Gateway cho Search.
