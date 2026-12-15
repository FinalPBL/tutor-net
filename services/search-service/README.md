# TutorNET Search Service

Tutor snapshot pagination is available at `GET /api/v1/search/tutors/snapshot`.
It requires a learner JWT and the same filters and size on every request. The
response includes an exact frozen total and a nullable continuation cursor.
The cursor expires 60 seconds after the first request. Start again after a 410
and discard pages from the expired traversal. The existing offset API keeps
its original response. Snapshot consistency applies to the Search index view.

Enable snapshots with a deployment-specific base64-encoded 32-byte
`SEARCH_SNAPSHOT_CURSOR_KEY` shared by Search replicas via approved secret
configuration. An unset key disables snapshots. Rotating the key invalidates
existing cursors. The Elasticsearch principal needs read access to the tutor
alias and permissions for its PIT lifecycle.

Search giúp hai nhóm người dùng tìm nhau:

- **Learner** tìm Tutor.
- **Tutor** tìm Opportunity (yêu cầu học) đang mở.

Search không sở hữu dữ liệu gốc. Nó chỉ giữ một **bản sao để tìm kiếm** trong
Elasticsearch, được cập nhật từ event của các service nguồn. PostgreSQL của Search
chỉ lưu tiến độ rebuild index.

> **Trạng thái (03/12/2026, commit `94f80f0e`, nhánh `feat/search-service`):** API và
> pipeline đã chạy được, build gate xanh (159 unit test + 34 integration test). Search
> **chưa** E2E với các service khác vì phía owner còn thiếu dữ liệu và endpoint. Xem
> [Còn thiếu gì](#còn-thiếu-gì).

## 1. API

| Endpoint | Ai được gọi |
|---|---|
| `GET /api/v1/search/tutors` | JWT có role `LEARNER` |
| `GET /api/v1/search/opportunities` | JWT có role `TUTOR` |
| `POST /internal/v1/search/index-rebuilds` | Scope `search.rebuild` và `client_id` nằm trong allowlist |
| `GET /internal/v1/search/index-rebuilds[/{id}]` | Cùng quyền vận hành như trên |

**Bộ lọc khi tìm Tutor** gồm môn, lớp, khu vực, hình thức (ONLINE/OFFLINE), lịch, giá
và điểm đánh giá tối thiểu.

- Các nhóm filter khác nhau được kết hợp bằng AND.
- Lặp lại một tham số ID (ví dụ `subjectId=a&subjectId=b`) nghĩa là OR.
- Giá phải đúng tiền tệ và đơn vị.
- Lịch của Tutor phải chứa trọn khoảng thời gian được yêu cầu.
- Tutor chưa có đánh giá không khớp `minRating`.

**Response** có dạng `{items, page, size, hasNext}`. Mỗi item có ID để client mở trang
chi tiết ở service owner.

- `page` bắt đầu từ 0, `size` từ 1 đến 100, tối đa 10.000 kết quả.
- Sort Tutor: `price_asc`, `price_desc`, `rating_desc`.
- Sort Opportunity: `newest`.
- Tham số lạ hoặc sai định dạng trả về `400`. Thiếu token trả `401`, sai role trả `403`.

Ví dụ:

```bash
curl -H "Authorization: Bearer $TUTOR_JWT" \
  "http://localhost:8080/api/v1/search/opportunities?mode=ONLINE&sort=newest&size=20"
```

Chi tiết đầy đủ nằm trong [OpenAPI](../../contracts/openapi/search-service/search-service-v1.yaml).

## 2. Dữ liệu vào từ đâu

| Nguồn | Search nhận gì | Cách lấy | Cờ bật (mặc định `false`) |
|---|---|---|---|
| Profile | tên, bio, khu vực, hình thức, giá | Event `profile.events.v1`, sau đó gọi lại REST của Profile | `SEARCH_LEGACY_PROFILE_ENABLED` |
| Skill | cặp môn–lớp | Event `skill.events`, sau đó gọi `GET /api/v1/tutors/{id}/capability` | `SEARCH_LEGACY_SKILL_ENABLED` |
| Review | điểm trung bình, số review | Event `review.events.v1` (`reputation.updated`), dữ liệu có sẵn trong event | `SEARCH_LEGACY_REPUTATION_ENABLED` |
| Marketplace | Opportunity | Event `marketplace.events.v1`, dữ liệu có sẵn trong event | `SEARCH_LEGACY_OPPORTUNITY_ENABLED` |
| Scheduling | lịch rảnh | Chưa có service | — |

Ngoài các chế độ trên, Search còn hỗ trợ một contract chuẩn: topic `search.*.v1` có
`revision`, kèm endpoint export dùng để rebuild. Chưa owner nào cài contract này.

Bật chế độ owner-event cho một nguồn thì **không** dùng được event `search.*.v1` và
full rebuild cho nguồn đó (rebuild trả mã `<SOURCE>_EXPORT_VERSION_REQUIRED`).

Cách Search ánh xạ event của Marketplace:

- `opportunity.created` và `opportunity.updated` ghi đè snapshot. Trạng thái
  `CANCELLED` được lưu thành `DELETED`. Hình thức `BOTH` được lưu thành ONLINE và
  OFFLINE.
- `opportunity.cancelled` chuyển Opportunity sang `DELETED`.
- `offer.accepted` chuyển Opportunity sang `CLOSED`.

Lỗi parse hoặc sai key không được retry mà đi thẳng vào DLT: `<topic>.DLT` với topic
`search.*`, `search.<topic>.DLT` với topic của owner (Search tự khai báo các DLT này).

Chi tiết: [integration-contracts.md](docs/search/integration-contracts.md).

## 3. Chạy thử trên máy

Yêu cầu: JDK 21+, Docker.

**Build và test** (chạy unit, ArchUnit, Testcontainers, Spotless, JaCoCo ≥ 60%):

```bash
./mvnw -U -B -ntp clean verify
```

**Chạy app thật**

1. Bật hạ tầng:

   ```bash
   docker run -d --name search-postgres -p 5432:5432 \
     -e POSTGRES_DB=search -e POSTGRES_USER=search -e POSTGRES_PASSWORD=service_password postgres:18
   docker run -d --name search-es -p 9200:9200 \
     -e discovery.type=single-node -e xpack.security.enabled=false elasticsearch:9.1.5
   docker run -d --name search-kafka -p 9092:9092 apache/kafka:4.1.0
   ```

2. Đặt biến môi trường theo [.env.example](.env.example). Spring Boot không tự đọc file
   `.env`, nên hãy `export` trong shell hoặc cấu hình trong IDE. Tối thiểu cần:

   ```bash
   export SEARCH_ENABLED=true KAFKA_ENABLED=true DB_PASSWORD=service_password \
     SEARCH_ISSUER=<issuer> SEARCH_JWK_SET_URI=<issuer>/jwks.json \
     SEARCH_LEGACY_OPPORTUNITY_ENABLED=true SEARCH_LEGACY_REPUTATION_ENABLED=true
   java -jar target/search-service-0.1.0-SNAPSHOT.jar
   ```

3. Bắn event mẫu vào `marketplace.events.v1`, rồi gọi API bằng token có role `TUTOR`.

Khi chưa đặt `SEARCH_ENABLED=true`, mọi request đều bị từ chối (`DENY_ALL`).

## 4. Còn thiếu gì

Đây là các BACKEND_CONTRACT_GAP. Chúng cần owner tương ứng sửa, Search không tự sửa.

| Owner | Thiếu | Hậu quả |
|---|---|---|
| Marketplace | `areaIds`, currency, khung giờ tuyệt đối, revision | Opportunity không khớp filter khu vực và giá |
| Review | Không service nào cung cấp endpoint eligibility (`REVIEW_ELIGIBILITY_URL`) | Chưa tạo được review, nên chưa có `reputation.updated` |
| Identity | Credential service-to-service cho Search | Chưa gọi thật được Profile và Skill |
| Scheduling | Chưa có service | Filter lịch luôn rỗng |
| Tất cả | Endpoint export và revision | Chưa full rebuild được, và replay event cũ có thể ghi đè dữ liệu mới |

## 5. Cấu trúc code

```
domain/                 projection, tiêu chí tìm kiếm, job rebuild (Java thuần)
application/port, usecase  điều phối query, ghi projection, rebuild
adapter/in/web          REST controller
adapter/in/messaging    Kafka consumer (versioned + Profile/Skill/Review/Marketplace)
adapter/out/...         Elasticsearch, HTTP tới owner, PostgreSQL
infrastructure/         wiring, security, Kafka config
```

Ranh giới được kiểm tra bằng ArchUnit. Đọc [AGENTS.md](AGENTS.md) trước khi sửa code.

## Tài liệu liên quan

| Tài liệu | Nội dung |
|---|---|
| [PLAN.md](PLAN.md) | Checklist và tiến độ |
| [design-decisions.md](docs/search/design-decisions.md) | Quyết định thiết kế |
| [integration-contracts.md](docs/search/integration-contracts.md) | Contract với từng owner |
| [runbook.md](docs/search/runbook.md) | Rebuild, DLT, cấu hình |
| [verification.md](docs/search/verification.md) | Bằng chứng kiểm thử |
| [postman/](postman/README.md) | Request mẫu |
