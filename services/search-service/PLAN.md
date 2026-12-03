# Kế hoạch triển khai Search Service

> Cập nhật: **28/10/2026**. Phạm vi người dùng đã xác nhận: **đầy đủ Tutor + Opportunity, chia từng mốc**.
>
> Trạng thái: **đã triển khai API Tutor + Opportunity, projection và rebuild trong Search; đã verify và bàn giao bản tích hợp mô phỏng**.
> Người dùng đã chấp thuận semantics filter và triển khai Search với contract nguồn dự thảo, kiểm thử giả lập. **Chỉ sửa trong Search, tuyệt đối không sửa Identity**. Các GAP tích hợp owner thật vẫn mở.
> Quyết định hiện hành: [design-decisions](docs/search/design-decisions.md), [OpenAPI](docs/search/openapi.yaml), [integration-contracts](docs/search/integration-contracts.md). Bằng chứng: [verification](docs/search/verification.md). Phần khảo sát bên dưới được giữ làm mốc lịch sử; đề xuất cũ được thay bằng quyết định tại các tài liệu này.

## Follow-up 25/11/2026 — đối chiếu nhánh nguồn

Đã fetch và đọc ba nhánh Profile/Skill/Marketplace; commit và kết quả ở
[branch audit](docs/search/integration-contracts.md#branch-audit--2026-11-25).
Các ghi chú khảo sát 27/10 bên dưới là lịch sử, không mô tả phiên bản owner mới nhất.

- Profile: reuse adapter hiện có; contract event/snapshot vẫn khớp. Credential,
  export/version và account invalidation chưa được đóng bằng E2E thật.
- Skill: bổ sung adapter notification + HTTP theo teachingPairs thực tế. Không
  tự bật Kafka/mode; không coi updatedAt là revision. Full rebuild bị chặn trong mode này.
- Marketplace: đã có source, nhưng thiếu event tạo/sửa, stable export/revision và
  mapping khu vực/tiền tệ/lịch. Ghi BACKEND_CONTRACT_GAP, không sửa owner.
- Search: hỗ trợ header access token Identity `at+jwt`, giữ kiểm tra JWT và role.
- Không đóng GAP-01…08 chỉ bằng đọc branch hoặc simulation.

## 1. Mục tiêu và cách theo dõi

Search Service cung cấp tìm kiếm Tutor cho Learner và tìm Opportunity đang `OPEN` cho Tutor. Service sở hữu Search API, Elasticsearch read model và vòng đời rebuild; dữ liệu nghiệp vụ gốc vẫn thuộc các service nguồn.

Thứ tự thực hiện: **chốt contract → khởi tạo service → nền tảng dữ liệu → đồng bộ Tutor → API Tutor → Opportunity → rebuild → nghiệm thu**. Có thể làm adapter/test bằng contract mock khi service nguồn chưa sẵn sàng, nhưng phải ghi rõ mức kiểm chứng.

Quy ước trạng thái:

| Trạng thái | Ý nghĩa |
|---|---|
| `TODO` | Chưa bắt đầu |
| `DOING` | Đang làm; ghi người phụ trách và việc tiếp theo |
| `BLOCKED` | Bị chặn bởi quyết định/contract cụ thể; ghi mã gap |
| `DONE` | Đã có đầu ra và bằng chứng kiểm tra |
| `DEFERRED` | Đã thống nhất để sau; không tính là hoàn thành baseline |
| `NOT_RUN` | Kiểm tra chưa chạy; không được diễn giải thành PASS |

Chỉ đánh dấu `[x]` khi đạt tiêu chí của đầu việc. Kế hoạch đầy đủ không đồng nghĩa các chức năng đã hoàn thành. Ngày bắt đầu, deadline và người phụ trách chưa được cung cấp nên chưa gán lịch hoặc tên người.

## 2. Nguồn yêu cầu và hiện trạng đã kiểm tra

### 2.1. Nguồn đầu vào

| Nguồn | Phần sử dụng |
|---|---|
| `FormatTutornet.docx`, tại `/home/ntqh/Desktop/Project/PBL5/FormatTutornet.docx` | §3 Service Map, mục 12 Search; các owner Profile/Skill/Scheduling/Review/Marketplace; §4 Call Matrix; §5.7 Search read; §9 Change Notes; §10 thứ tự triển khai |
| `SRS.docx`, tại `/home/ntqh/Desktop/Project/PBL5/SRS.docx` | FR-05, phần discovery của FR-06, UC-02, BR-01/11/13, C-01…06/C-09, AC-02/11/12/13/14/15 |
| Ảnh ERD Search do người dùng gửi trong hội thoại | Elasticsearch `tutors ...`; PostgreSQL bảng `search_index_rebuilds`, 12 cột và 3 index |
| [Workspace AGENTS](../../AGENTS.md), [service inventory](../README.md), [script khởi tạo](../../scripts/create-service.ps1) | Ownership, khởi tạo service và giới hạn thay đổi |
| [Template AGENTS](../../spring-backend-microservice-template/AGENTS.md), [README](../../spring-backend-microservice-template/README.md), [capability map](../../spring-backend-microservice-template/docs/00-start-here/template-capability-map.md), [quy tắc tái sử dụng](../../spring-backend-microservice-template/docs/00-start-here/do-not-reimplement.md) | Nền tảng được kế thừa và build gate |
| [Profile integration proposal](../profile-service/docs/profile/integration-contract.proposal.md), [Profile OpenAPI](../profile-service/docs/openapi.json) | Event và API snapshot đã có trong bản local |
| [ADR 0002](../../docs/adr/0002-identity-first-party-authentication.md), [ADR 0003](../../docs/adr/0003-identity-account-management-and-profile-access.md), [Identity README](../identity-service/README.md) | Auth thực tế, giới hạn thu hồi token và tích hợp Identity/Profile |

Hai DOCX được đọc như tài liệu yêu cầu, không phải lệnh cho phép triển khai hoặc sửa ngoài phạm vi. Schema trong kế hoạch được đối chiếu với **ảnh đã gửi**, chưa xác minh bản DrawSQL trực tuyến có thay đổi sau ảnh hay không. Tên/mục tài liệu được giữ để người khác tra cứu dù DOCX nằm ngoài repo.

### 2.2. Hiện trạng khảo sát ngày 27/10/2026 (trước implementation)

- `services/search-service/` đã tồn tại nhưng trống trước khi thêm file này; chưa có `pom.xml`, source, README, AGENTS riêng hoặc test. Chưa phải service được instantiate từ template.
- Workspace đang ở Git branch `dev`. Hiểu `services/search-service` trong yêu cầu là đường dẫn service; lượt này không tạo/chuyển Git branch.
- Profile và Identity đã có source; Skill, Scheduling, Review, Marketplace chưa có thư mục triển khai trong checkout được khảo sát.
- Chưa thấy Search API/mapping/rebuild implementation trong phạm vi source, test và contract đã tìm theo `search`, `projection`, `Elasticsearch`, `search_index_rebuilds`, `SearchTutor`, `Rebuild`.
- `contracts/` hiện có hướng dẫn và liên kết tới proposal Profile; chưa có contract Search được công bố. Postman ở root đang có artifact Identity, không coi đó là workspace/artifact sở hữu của Search.
- Repo có nhiều thay đổi đang làm ở service khác và template. Cần chọn baseline template đã kiểm chứng khi khởi tạo, không coi working tree hiện tại là bản phát hành đã duyệt.

## 3. Phạm vi và truy vết yêu cầu

| Mã kế hoạch | Yêu cầu | Nguồn | Đầu ra cần có |
|---|---|---|---|
| REQ-01 | Tìm Tutor theo Subject, Grade, khu vực, hình thức học, availability, giá, đánh giá | FR-05, AC-02, Format §3.12 | API và truy vấn Elasticsearch; test từng filter và tổ hợp |
| REQ-02 | Trả danh sách rỗng hợp lệ, từ kết quả mở hồ sơ chi tiết | UC-02, FR-05 | Response danh sách có ID để client lấy detail ở Profile |
| REQ-03 | Tutor tìm Opportunity đang mở | FR-06, Format §3.12 | Index/API Opportunity; loại kết quả đã đóng/xóa theo projection hiện hành |
| REQ-04 | Không fan-out tới các owner trong mỗi request tìm kiếm | Format §3.12/5.7, SRS §2.7.1, AC-15 | Query nghiệp vụ đọc Elasticsearch; có test chứng minh không gọi owner |
| REQ-05 | Search là read model, không có authority thực hiện command | BR-11, AC-13 | Không tạo Offer/Relationship/Review; hành động tiếp theo do owner revalidate |
| REQ-06 | Xác thực và phân quyền phía backend | UC-02, BR-01, AC-11 | Chính sách Learner/Tutor/admin, JWT validation, test từ chối truy cập |
| REQ-07 | Projection cập nhật bất đồng bộ, chịu được trùng/lỗi | Format §4, SRS §2.7.3, AC-14 | Consumer, retry/DLT, chống ghi đè dữ liệu mới và recovery |
| REQ-08 | Có thể tái tạo index và theo dõi quá trình | Format §3.12, ảnh ERD | `search_index_rebuilds`, worker, API vận hành và runbook |
| REQ-09 | Chưa tự đặt trọng số ranking/quota/SLA | BR-12/13, C-09, SRS §2.9 | Ghi quyết định còn mở; không hard-code ranking kinh doanh |
| REQ-10 | Kiểm thử mục tiêu khoảng 50 user đồng thời | AC-15 | Báo cáo tải, lỗi, latency đo được; không tự đặt p95/p99 thành SLA |

Ngoài phạm vi Search: CRUD Tutor/Subject/Availability/Opportunity, đặt lịch, Offer/Accept, tính reputation gốc, Subscription quota, Feed, chat, thanh toán. Autocomplete, semantic/vector search, cá nhân hóa, tìm Social Post và geo-radius chưa có yêu cầu baseline; không tự đưa vào triển khai.

## 4. Ranh giới kiến trúc và tái sử dụng

```mermaid
flowchart LR
    Client[Web / Mobile] --> Gateway[Gateway của hệ thống]
    Gateway --> Query[Search API]
    Query --> ES[(Elasticsearch read model)]
    Sources[Profile / Skill / Scheduling / Review / Marketplace] --> Kafka[Kafka]
    Kafka --> Consumer[Search projection use cases]
    Consumer --> ES
    Consumer -. đọc snapshot khi contract yêu cầu .-> OwnerAPI[API nội bộ của owner]
    Admin[Người vận hành có quyền] --> Rebuild[Rebuild use cases]
    Rebuild --> PG[(PostgreSQL metadata rebuild)]
    Rebuild --> OwnerAPI
    Rebuild --> ES
```

Sơ đồ mô tả kiến trúc đích, không khẳng định Gateway hoặc các producer đã chạy. Background consumer/rebuild được gọi API owner theo contract; cấm biến request tìm kiếm thành luồng gọi Profile + Skill + Scheduling + Review + Marketplace. Xác thực token/JWKS là hạ tầng bảo mật, không phải cách bổ sung dữ liệu nghiệp vụ thiếu trong kết quả tìm kiếm.

| Phần việc | Phân loại | Cách làm |
|---|---|---|
| Khởi tạo ứng dụng | REUSE | Dùng script; kế thừa Clean Architecture và Maven Wrapper |
| Error, actor, ID, thời gian, correlation | REUSE | `ApiProblemFactory`, `CurrentActorProvider`, `IdGenerator`, `Clock`, `RequestContextHolder` |
| Kafka envelope/error handling, HTTP timeout/resilience, scheduling | COMPOSE | Dùng nền tảng hiện có; adapter Search chứa logic riêng |
| Tutor/Opportunity projection, query, rebuild lifecycle | CREATE | Chỉ trong Search; đã tìm nhưng chưa có implementation để tái sử dụng |
| Contract Profile | REUSE / EXTEND có thỏa thuận | Tái sử dụng notification + snapshot; ghi gap trước khi yêu cầu owner mở rộng |
| Elasticsearch client, mapping và wiring | CREATE trong service | Chọn phiên bản tương thích baseline thực tế; không nâng template chỉ vì Search |

Lựa chọn capability đã áp dụng trong bản local: Kafka bật tường minh trong integration test; mặc định runtime vẫn tắt. Inbox/Outbox/Idempotency/Cache giữ tắt. Chi tiết trong design-decisions. Bảng dưới giữ định hướng ban đầu:

| Capability | Kế hoạch kích hoạt |
|---|---|
| Kafka | Cần cho projection theo kiến trúc; chỉ bật rõ `platform.messaging.kafka.enabled=true` ở mốc tích hợp đã chốt contract |
| Inbox | Đánh giá ở mốc 1/4; mặc định tắt. Nếu chọn, dùng Inbox kế thừa và kiểm thử ranh giới PostgreSQL–Elasticsearch; không viết cơ chế Inbox thứ hai |
| Outbox | Giữ tắt khi Search chưa có nhu cầu publish sự kiện nghiệp vụ đáng tin cậy |
| REST Idempotency | Giữ tắt ban đầu; cân nhắc riêng thao tác tạo rebuild nếu cần replay HTTP. Không bật cho mọi API |
| Cache | Giữ tắt; không thêm Redis query cache khi chưa đo nhu cầu |

Search dùng Elasticsearch do workload filter/sort/read model đã được tài liệu hệ thống chỉ rõ. Đây không phải lý do thêm CQRS framework, Event Sourcing, hai PostgreSQL hoặc shared domain JAR. Nếu cần ghi quyết định hệ thống bổ sung, đặt ADR đúng `docs/adr/`; file này không thay thế ADR.

## 5. Dữ liệu Elasticsearch cần thiết kế

### 5.1. Tutor projection

Đề xuất một document cho một `userId`; index vật lý có version, alias ổn định, ví dụ `tutors-v1-<generation>` và `tutors-read`. Tên chính thức chốt ở mốc 1.

| Nhóm dữ liệu | Owner | Quy tắc cần thực hiện |
|---|---|---|
| `userId`, tên, bio ngắn, avatar công khai, điều kiện được hiển thị | Profile; Identity sở hữu trạng thái tài khoản/quyền | Chỉ lấy whitelist công khai; xác định luồng loại Tutor private/disabled/mất role |
| Khu vực dạy, hình thức học | Profile | Filter theo ID/mã thống nhất; không dùng địa chỉ riêng làm trường công khai |
| Giá, đơn vị tính, currency | Profile | Giữ liên hệ amount–billingUnit–currency; không so giá theo giờ với theo buổi nếu chưa có quy tắc quy đổi |
| Subject–Grade–Skill/capability | Skill | Giữ quan hệ trong cùng capability; không tạo tổ hợp môn/lớp không có thật |
| Availability | Scheduling | Giữ ngày/khung giờ/timezone và ngoại lệ theo contract; không suy ra từ Learning Session |
| Điểm trung bình, số review | Review | Sao chép summary từ owner; không tự tính lại Review nghiệp vụ |
| Metadata projection | Search | Schema version, thời điểm index, version/checkpoint theo từng nguồn nếu contract cung cấp |

Các mảng có quan hệ giữa trường, như capability, rate và time slot, cần mapping/query bảo toàn từng phần tử. Ví dụ Tutor dạy Toán lớp 10 và Lý lớp 12 **không** được match Toán lớp 12. `nested` là một lựa chọn để tránh ghép chéo phần tử; chỉ dùng tại chỗ cần quan hệ và có test về chi phí. Tham chiếu: [Elastic nested field](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/nested).

Checklist semantics cần chốt trước khi viết query:

- [x] AND giữa các nhóm filter; OR/AND trong danh sách nhiều Subject/Grade phải ghi rõ trong contract.
- [x] Giá min/max bao gồm biên nào, đơn vị tiền, precision, cách chọn rate để filter và sort; filter/sort phải dùng cùng nhóm rate phù hợp.
- [x] Availability là overlap hay chứa trọn thời gian yêu cầu; recurring week hay khoảng ngày cụ thể; timezone, qua nửa đêm và ngoại lệ.
- [x] Dùng khu vực giảng dạy hay nơi cư trú; quy tắc với hình thức ONLINE/OFFLINE/HYBRID theo enum owner.
- [x] Tutor chưa có review: dùng trạng thái chưa đánh giá, không tự biến thành điểm 0; chốt cách lọc/sort null.
- [x] Nguồn chưa đồng bộ phải phân biệt với giá trị rỗng hợp lệ; không tự điền lịch/giá/rating giả.
- [x] Snapshot private/disabled phải gỡ dữ liệu công khai; event Skill/Review đến sau không được làm Tutor xuất hiện trở lại.
- [x] Không index certificate file riêng tư, email, số điện thoại, credential hoặc URL ký ngắn hạn. Contract avatar cần giải quyết URL hết hạn mà không gọi Profile trong request search.

### 5.2. Opportunity projection

Đề xuất document theo `opportunityId`, index `opportunities-v1-<generation>`, alias `opportunities-read`. Marketplace là owner của ID, chủ sở hữu, nội dung công khai, Subject/Grade yêu cầu, khu vực/mode, thời gian mong muốn, ngân sách nếu có, trạng thái và các timestamp.

- Luôn áp dụng điều kiện trạng thái `OPEN` theo projection hiện hành. Create/update/close/delete phải có đường cập nhật index; nếu có thời hạn, chốt cả cách xử lý hết hạn theo đồng hồ.
- Không suy diễn tất cả filter Tutor đều áp dụng được cho Opportunity. Contract Marketplace quyết định các trường sẵn có, đặc biệt budget, preferred time và thời hạn.
- Đóng do Accept Offer phải làm Opportunity mất khỏi kết quả sau khi event được xử lý. Event cũ không được mở lại bản ghi đã đóng.
- Vì eventual consistency, kết quả có thể tạm cũ khi event chưa tới; Submit Offer vẫn phải được Marketplace kiểm tra trạng thái authoritative.

### 5.3. Query, phân trang và sort

- Đề xuất API filter có giới hạn size, whitelist sort, validation từ khóa và thời gian truy vấn; không nhận trực tiếp Elasticsearch DSL/script/index name từ client.
- Chọn offset có giới hạn hoặc cursor tại mốc 1; không triển khai hai chuẩn phân trang không cần thiết. Nếu chọn cursor, ràng buộc với filter/sort, xử lý cursor hết hạn và tránh lộ thông tin nội bộ.
- Sort cần tie-breaker ổn định bằng ID. Nếu yêu cầu nhất quán qua nhiều trang khi index thay đổi, đánh giá `search_after` kết hợp point-in-time; chỉ tie-breaker chưa đủ bảo đảm không trùng/thiếu khi dữ liệu đổi. Tham chiếu: [Elastic pagination](https://www.elastic.co/docs/reference/elasticsearch/rest-apis/paginate-search-results).
- Các sort theo field công khai là đề xuất cần chốt; thứ tự mặc định cũng là quyết định còn mở. Không tự đặt điểm tổng hợp từ giá/rating/khoảng cách/availability, hoặc boost trả phí.
- Tìm từ khóa có/không dấu, analyzer tiếng Việt và relevance là hạng mục làm rõ. SRS hiện yêu cầu bộ lọc, chưa chốt full-text ranking.

## 6. PostgreSQL: bảng `search_index_rebuilds`

Bảng dưới đây chép cấu trúc nhìn thấy trong ảnh; dấu `?` trên ảnh được hiểu là nullable. Default, CHECK, enum status và unique constraint chưa có trong ảnh, do đó phần bổ sung phía dưới chỉ là đề xuất.

| Cột | Kiểu theo ảnh | Nullable | Mục đích |
|---|---|---|---|
| `id` | `uuid` | Không | Khóa chính của lần rebuild |
| `index_type` | `varchar(50)` | Không | Loại projection |
| `source_index` | `varchar(150)` | Có | Index trước rebuild; null khi khởi tạo lần đầu |
| `target_index` | `varchar(150)` | Không | Index mới |
| `status` | `varchar(30)` | Không | Trạng thái vận hành |
| `processed_documents` | `bigint` | Không | Bộ đếm theo semantics đã chốt |
| `failed_documents` | `bigint` | Không | Bộ đếm lỗi theo semantics đã chốt |
| `started_at` | `timestamptz` | Có | Thời điểm bắt đầu |
| `completed_at` | `timestamptz` | Có | Thời điểm kết thúc |
| `error_message` | `text` | Có | Lỗi đã loại thông tin nhạy cảm |
| `created_at` | `timestamptz` | Không | Tạo bản ghi |
| `updated_at` | `timestamptz` | Không | Cập nhật bản ghi |

Ảnh có ba index riêng trên `index_type`, `status`, `created_at`. Không có FK sang DB service khác và không có bảng Tutor/Opportunity SQL trong Search.

Đề xuất cần duyệt khi thiết kế migration:

- `index_type` whitelist cho Tutor và Opportunity; server tự sinh target index, không nhận tùy ý tên index từ caller.
- Counter mặc định 0, không âm; định nghĩa rõ đếm document duy nhất hay lượt xử lý. Retry không được khiến progress báo sai hoặc cho phép swap khi còn lỗi chưa xử lý.
- Lifecycle gợi ý: `QUEUED → RUNNING → VERIFYING → SWITCHING → SUCCEEDED`; lỗi chuyển `FAILED`. Chưa cần API cancel nếu chưa định nghĩa được điểm hủy an toàn.
- Một rebuild active cho mỗi `index_type`; đánh giá unique partial index/claim phù hợp PostgreSQL. Unique constraint không tự giải quyết worker crash hoặc lease hết hạn.
- `completed_at` cho trạng thái terminal; timestamps dùng `Clock` và UTC. Định nghĩa lỗi/bộ đếm ở mức đủ quan sát được, không ghi cả payload nhạy cảm vào `error_message`.
- 12 cột hiện tại **chưa mô tả** checkpoint nguồn, watermark Kafka, worker claim/lease/fencing. Mốc 1 phải chọn cơ chế lưu bền phù hợp hoặc giới hạn MVP là thất bại thì reconcile và chạy lại từ đầu. Nếu cần thêm cột/bảng operational, ghi đề xuất ERD và quyết định trước migration, không tự thêm ngầm.

Migration thuộc `src/main/resources/db/migration/search/` của service; chọn số version sau khi kiểm tra các migration kế thừa và cấu hình Flyway locations. Không đặt bảng này trong template hoặc sửa migration đã áp dụng.

## 7. API cần chốt trước implementation

Các đường dẫn/mã HTTP dưới đây là **bản đề xuất để review**, không phải API đã có hoặc mã bắt buộc do SRS quy định.

| Thao tác | Đường dẫn đề xuất | Kết quả/chính sách cần thống nhất |
|---|---|---|
| Tìm Tutor | `GET /api/v1/search/tutors` | Learner có quyền; filter theo REQ-01; `200` kể cả danh sách rỗng |
| Tìm Opportunity | `GET /api/v1/search/opportunities` | Tutor có quyền; chỉ `OPEN`; filter theo contract Marketplace |
| Tạo rebuild | `POST /internal/v1/search/index-rebuilds` | Service/operator credential có quyền riêng; `202` + ID/status URL; `409` nếu xung đột job active |
| Xem một rebuild | `GET /internal/v1/search/index-rebuilds/{id}` | Quyền vận hành; status, counter, timestamps, lỗi đã sanitize; `404` nếu không tồn tại |
| Xem lịch sử rebuild | `GET /internal/v1/search/index-rebuilds` | Quyền vận hành; filter index type/status và phân trang |

Checklist contract:

- [x] OpenAPI là nguồn chính cho HTTP; collection Postman chứa ví dụ/assertion chạy được và được cập nhật theo OpenAPI.
- [x] Định nghĩa tên/type/default/giới hạn của từng query param; reject dữ liệu sai, sort lạ, range đảo và size vượt giới hạn bằng lỗi validation theo contract.
- [x] Response chỉ có card công khai và metadata phân trang; chốt cách biểu diễn tổng số kết quả chính xác/ước lượng nếu có. ID cho phép client gọi detail tại owner.
- [x] Không tìm thấy là response rỗng; ES timeout/unavailable là lỗi dependency, không giả làm `200` rỗng. Quy tắc partial-shard failure phải rõ, đề xuất không trả partial success âm thầm.
- [x] Dùng ProblemDetail kế thừa; dự kiến phân biệt `400`, `401`, `403`, `404`, `409`, `503` theo từng operation, không thêm error envelope khác.
- [ ] JWT issuer/audience/JWKS, role/permission và cơ chế cấp quyền cho worker được thống nhất với Identity. Không mặc định `search-service` là audience nếu hệ thống đang dùng `tutornet-api`.
- [x] Endpoint nội bộ phải có xác thực/phân quyền thực sự; không coi prefix `/internal` hoặc Gateway là cơ chế bảo vệ duy nhất.
- [x] Baseline UC-02 yêu cầu Learner đăng nhập; không mở anonymous search chỉ vì có Tutor public. Quyền đa vai trò/admin cần ma trận rõ ràng.
- [ ] Quy tắc token bị thu hồi/tài khoản bị khóa phải thống nhất với ADR Identity; không hứa thu hồi tức thời chỉ bằng kiểm tra chữ ký JWT.

## 8. Đồng bộ projection và hợp đồng còn thiếu

### 8.1. Bằng chứng Profile hiện có

Theo [proposal](../profile-service/docs/profile/integration-contract.proposal.md) và [ProfileEventJournal](../profile-service/src/main/java/com/tutornet/profile/adapter/out/messaging/ProfileEventJournal.java): topic `profile.events.v1`, key `userId`, event type `profile.changed` hoặc `profile.rate.changed`, version schema 1, payload chỉ có `userId`.

Theo [InternalProfileController](../profile-service/src/main/java/com/tutornet/profile/adapter/in/web/InternalProfileController.java) và [InternalProjectionPort](../profile-service/src/main/java/com/tutornet/profile/application/port/in/InternalProjectionPort.java): `GET /internal/v1/profiles/{userId}` trả `userId`, `tutorPublic`, `tutor`; endpoint kiểm tra service JWT với `client_id` được cấu hình và scope `profile.projection.read`. [Use case snapshot](../profile-service/src/main/java/com/tutornet/profile/application/usecase/InternalProjectionService.java) kiểm tra access-context Identity trước khi trả Tutor công khai.

Hệ quả cho Search:

1. Event này là thông báo invalidation, **không phải full Tutor document**. Consumer đọc snapshot khi xử lý background rồi cập nhật phần Profile của projection.
2. Contract hiện chưa cung cấp source revision trong snapshot và API quét toàn bộ Tutor để bootstrap/rebuild. Không thể tái tạo đầy đủ từ một tập `userId` đã biết hoặc từ event còn trong retention một cách mặc định.
3. Proposal Profile còn nêu OAuth client credentials cho tích hợp Identity cũ, nhưng ADR 0003 đã chuyển Profile → Identity thật sang Basic credential. Điều đó **không** tự cấp credential cho Search → Profile. Cơ chế cấp service JWT phù hợp endpoint Profile vẫn cần thỏa thuận.
4. Identity hiện có schema outbox nhưng README chưa ghi implementation publish Kafka hoàn chỉnh. Không giả định event khóa tài khoản/thu hồi role đã đến Search.

### 8.2. Danh sách phụ thuộc và gap

| Mã | Owner cần phối hợp | Cần có | Điều kiện hiện tại / tác động |
|---|---|---|---|
| GAP-01 | Profile + Identity | Credential Search → Profile, scope, audience, rotation; owner của cơ chế cấp token | Có yêu cầu token ở endpoint nhưng chưa xác nhận flow cấp token thật cho Search; chặn tích hợp thật |
| GAP-02 | Profile | Snapshot có version/semantics chống cũ; API export/list phân trang, tombstone/private/delete | Chỉ có snapshot từng ID trong phần đã khảo sát; chặn rebuild đầy đủ và bảo đảm chống ghi đè cũ |
| GAP-03 | Skill | Contract Tutor capability + taxonomy change; ID Subject/Grade/Skill; snapshot/export/version | Chưa có service trong checkout; chặn nghiệm thu filter môn/lớp đầy đủ |
| GAP-04 | Scheduling | Contract availability, timezone/recurrence/exception, event và export | Chặn filter lịch và rebuild phần availability |
| GAP-05 | Review | Reputation summary/change/delete, số review và semantics unrated | Chặn filter/rating sort đầy đủ |
| GAP-06 | Marketplace | Opportunity snapshot/export + lifecycle event, `OPEN`/closed/delete/expiry, trường công khai | Chặn tích hợp Opportunity thật |
| GAP-07 | Identity + Profile | Luồng ẩn Tutor khi account disabled/locked/mất role; giới hạn độ trễ và refresh/reconciliation | Chưa thấy contract delivery hoàn chỉnh; thiếu nó có thể để lại Tutor không còn được hiển thị |
| GAP-08 | Search + owner nguồn | Consistent snapshot/cursor, watermark/catch-up, retention, retry và DLT replay | Chặn cam kết rebuild an toàn khi dữ liệu nguồn tiếp tục thay đổi |

Mỗi gap phải có contract đề xuất, người phụ trách và bằng chứng tích hợp trước khi đóng. Có thể tiếp tục code/test bằng fixture hoặc mock dựa trên contract đã thống nhất; không coi mock là bằng chứng producer thật. Implementation chỉ ở Search. Người dùng đã duyệt dùng draft/mock cho GAP-02…06/08, nhưng không đóng các gap owner thật.

### 8.3. Yêu cầu xử lý event

- Tái sử dụng [EventEnvelope thực tế](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/messaging/EventEnvelope.java): `eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, `traceId`, `correlationId`, `causationId`, `payload`. Đối chiếu source khi tài liệu capability cũ mô tả khác.
- `eventVersion` là version **schema**, không phải revision aggregate. `occurredAt` cũng không đủ làm khóa thứ tự khi clock khác nhau hoặc event đến muộn.
- Upsert theo ID ổn định; cập nhật từng phần thuộc owner, tránh Profile update làm mất Skill/Review. Không có global ordering giữa các topic.
- Chọn source revision theo từng owner + update có điều kiện, hoặc cơ chế serialize/coalesce/refetch đã chứng minh không ghi đè snapshot mới. Trong chế độ versioned không fan-out snapshot khi nhận event; backfill revision cũ và live revision mới được kiểm thử. Với chế độ legacy, serialized fetch loại bỏ hai response ngược thứ tự theo cùng ID; không coi “luôn fetch latest” tự giải quyết race.
- Chỉ coi event thành công sau khi các tác động cần thiết đã thành công; nếu bulk ES chỉ lỗi một số item, phải xử lý từng item lỗi. Ghi ES thành công nhưng crash trước commit offset sẽ phát lại và phải an toàn.
- Nếu chọn Inbox: PostgreSQL transaction không rollback được thao tác ES. ES thành công rồi DB rollback vẫn có replay; phải giữ upsert/delete idempotent. Không đánh dấu processed trước khi effect hoàn tất, không tuyên bố exactly-once.
- Retry có giới hạn/backoff cho lỗi tạm thời; lỗi schema/poison event vào DLT có trace/cause. Publish DLT thất bại không được coi record đã xử lý. Replay event cũ phải tôn trọng version/tombstone.
- Delete/ẩn cần chống resurrection: giữ version/tombstone hoặc chiến lược xác minh tương đương; event Skill/Review đến trước Profile không được tạo Tutor public thiếu điều kiện.
- Định danh consumer/dedup của rebuild phải tách theo generation; sự kiện đã xử lý cho index cũ không được bị bỏ qua khi dựng index mới.
- Chốt topic/key/event type của các owner còn thiếu theo contract, không tự invent rồi yêu cầu producer làm theo.

## 9. Quy trình rebuild cần triển khai

Mục tiêu: dựng index mới từ nguồn có thể khôi phục, kiểm chứng đủ dữ liệu và chuyển alias có kiểm soát. Copy index cũ có thể giúp đổi mapping nhưng **không chứng minh sửa được dữ liệu nguồn bị thiếu**.

1. **Nhận yêu cầu:** xác thực operator, validate `index_type`, bảo đảm không có job active cùng loại; ghi `QUEUED` và target do server sinh. Không trả thành công enqueue nếu DB không lưu được job.
2. **Claim job:** worker chuyển trạng thái có kiểm soát, ghi thời điểm bắt đầu. Chốt ownership/fencing và cách phát hiện job bỏ dở; `JobRunner` kế thừa chỉ bọc logging/error, không phải durable job queue hay distributed lock.
3. **Chuẩn bị generation mới:** tạo index bằng mapping đã version hóa; giữ alias đọc cũ trong lúc build.
4. **Chụp điểm bắt đầu/catch-up:** phối hợp export snapshot và Kafka offsets/watermark có khả năng phục hồi. Phải thu được thay đổi trong thời gian scan, kể cả delete/private/close. Không có nguồn đầy đủ hoặc retention đủ thì báo `BLOCKED`, không gọi đó là full rebuild.
5. **Backfill theo batch:** lấy dữ liệu qua API/export được owner cấp; giới hạn concurrency/batch, kiểm tra từng kết quả bulk, cập nhật counters. Không truy cập DB nguồn.
6. **Bắt kịp thay đổi:** replay/live catch-up vào target, giữ revision theo owner. Chốt barrier chuyển consumer sang generation mới để không có cửa sổ mất event; đồng bộ offset và index write phải chịu được retry.
7. **Verify:** kiểm tra mapping, source coverage, ID/count phù hợp dữ liệu eligible, filter mẫu, private/closed exclusion, pending failure và catch-up watermark. Không chỉ so tổng count rồi kết luận dữ liệu đúng.
8. **Chuyển alias:** dùng một yêu cầu alias update đã kiểm tra điều kiện; kiểm tra lỗi từng action và đọc lại alias trước khi ghi `SUCCEEDED`. Tham chiếu: [Elastic aliases](https://www.elastic.co/docs/manage-data/data-store/aliases). Việc đổi alias ES và cập nhật PostgreSQL **không cùng một transaction**.
9. **Reconcile khi crash:** nếu alias đã chuyển nhưng DB chưa ghi xong, kiểm tra alias/target để hoàn tất metadata; nếu chưa chuyển thì giữ index phục vụ cũ và đánh dấu/retry theo policy. Không khởi động worker cũ tiếp tục ghi sau khi mất ownership.
10. **Theo dõi và dọn dẹp:** lưu kết quả/metrics, giữ index cũ theo retention đã chốt. Không xóa ngay index trước khi kết thúc cửa sổ recovery. Rollback sau khi có dữ liệu mới phải catch-up index cũ hoặc rebuild lại; đổi alias ngược đơn thuần có thể làm mất cập nhật hoặc lộ dữ liệu đã ẩn.

**Giới hạn phải quyết định ở mốc 1:** resume từ checkpoint hay fail/reconcile/restart từ đầu; downtime/freshness cho phép trong cutover; metadata bổ sung nếu cần. Không cam kết zero downtime hoặc tự phục hồi hoàn toàn chỉ từ bảng ERD hiện tại.

## 10. Bản đồ file và layer dự kiến

Các layer dưới đây đã được tạo trong service bằng script và implementation. Base package: `com.tutornet.search`. Adapter PostgreSQL dùng JDBC/TransactionTemplate để cập nhật metadata và giữ advisory lock; không cần thêm JPA entity cho bảng vận hành này.

| Nơi thay đổi trong service | Nội dung |
|---|---|
| `PLAN.md`, `README.md`, `docs/search/` | Tiến độ, contract decision, mapping, integration/rebuild runbook và verification |
| `pom.xml` | Tái sử dụng RestClient cho Elasticsearch REST; Boot Kafka starter; giữ build gate kế thừa |
| `src/main/java/com/tutornet/search/domain/` | Criteria/value object và invariant của rebuild; Java thuần |
| `application/port/in/`, `application/usecase/` | Search Tutor, Search Opportunity, Apply Projection, Start/Get Rebuild |
| `application/port/out/` | Search/index administration, source snapshot/export, rebuild repository; không lộ ES/JPA type |
| `adapter/in/web/` | Controller/DTO validation/auth mapping, ProblemDetail |
| `adapter/in/messaging/` | Kafka listener/envelope mapping; gọi inbound port |
| `adapter/out/search/` | Elasticsearch client adapter, query builder, partial update, alias/mapping operations |
| `adapter/out/http/` | Client snapshot/export tới owner; dùng HTTP infrastructure kế thừa |
| `adapter/out/persistence/` | `JdbcRebuildStore`: metadata 12 cột, transaction/session lock và transition |
| `infrastructure/` | Wiring, cấu hình/security riêng Search, worker scheduling |
| `src/main/resources/search/` | Mapping/settings có version cho hai loại index |
| `src/main/resources/db/migration/search/` | Migration metadata Search, không có business table của owner |
| `src/main/resources/application*.yml` | Namespace/config riêng, feature flag tường minh, timeout/batch limit; không secrets |
| `src/test/`, `postman/` | Unit/architecture/integration/contract/failure tests và request assertion |

Contract HTTP/event ổn định sẽ công bố trong `contracts/openapi/` và `contracts/events/<producer>/` theo [governance](../../contracts/README.md), bằng đầu việc phối hợp riêng. Không ghi contract producer dưới ownership Search một cách ngầm định. Không sửa Gateway, template, infrastructure hay source service khác trong phạm vi file kế hoạch này.

## 11. Các mốc triển khai và checklist

| Mốc | Đầu ra chính | Phụ thuộc | Trạng thái |
|---|---|---|---|
| M0 | Khảo sát + kế hoạch + xác nhận phạm vi | DOCX, ERD, checkout | `DONE` |
| M1 | Quyết định thiết kế + draft contract | M0 | `DONE` cho draft đã duyệt; owner thật còn GAP |
| M2 | Service được instantiate, baseline verify | M1 về baseline/capability | `DONE` |
| M3 | Mapping + metadata DB + adapter nền tảng | M2, schema M1 | `DONE` bản local; failure injection nâng cao còn ghi riêng |
| M4 | Pipeline Tutor từ các owner | M3, GAP-01…05/07 | `DONE` với draft/mock; tích hợp thật `BLOCKED` |
| M5 | API Tutor đủ bộ filter | M3/M4, query contract M1 | `DONE` với dữ liệu mô phỏng |
| M6 | Pipeline + API Opportunity | M3, GAP-06 | `DONE` với draft/mock; Accept thật `BLOCKED` |
| M7 | Rebuild hai loại index + recovery | M4/M6, GAP-02/08 | `DONE` bản local; source guarantee thật còn GAP |
| M8 | Nghiệm thu tích hợp, tải và bàn giao | M5/M6/M7 | `DONE` bàn giao mock; E2E owner thật `BLOCKED` |

### M0 — Khảo sát và chốt phạm vi kế hoạch

- [x] Đọc hai DOCX và đối chiếu ảnh ERD.
- [x] Xác định owner là `services/search-service`, kiểm tra thư mục và source/contracts liên quan.
- [x] Đối chiếu Profile snapshot/event, auth Identity và template capability.
- [x] Người dùng xác nhận đầy đủ Tutor + Opportunity, chia từng mốc.
- [x] Lập checklist, khoảng trống contract và tiêu chí nghiệm thu trong file này.

**Hoàn thành khi:** có kế hoạch đặt đúng service và tách rõ hiện trạng, đề xuất, việc chưa làm. Không tính đây là hoàn thành code.

### M1 — Chốt thiết kế và contract trước khi code

**Bản local:** semantics đã được người dùng duyệt; OpenAPI/draft event/export đã viết. M1.3 còn mở vì chưa có xác nhận/credential từ owner thật. Không yêu cầu sửa Identity để hoàn thành prototype.

- [x] M1.1: Chọn baseline template đã verify; ghi commit hoặc snapshot làm nguồn khởi tạo.
- [x] M1.2: Chốt semantics filter/sort/pagination/security ở §5/7; lập ma trận quyền và response/error example.
- [ ] M1.3: Chốt từng gap §8 với owner; xác định phần có thể làm bằng mock và phần cần producer thật.
- [x] M1.4: Chốt alias/mapping/version, freshness, delete/privacy và concurrency khi merge nhiều nguồn.
- [x] M1.5: Chốt schema/state machine/counter/claim/checkpoint/cutover của rebuild; ghi quyết định ERD/ADR nếu mở rộng.
- [x] M1.6: Ghi lựa chọn Kafka/Inbox/Outbox/Idempotency/Cache rõ ràng; chọn phiên bản ES/client/test container tương thích, không tự lấy latest.
- [x] M1.7: Viết draft `docs/search/openapi.yaml`, `integration-contracts.md`, `design-decisions.md`; chưa gắn nhãn published khi owner chưa thống nhất.

**Hoàn thành khi:** mỗi luồng sắp implement có input/output, owner, nguồn dữ liệu và negative cases rõ. Ranking business có thể tiếp tục `OPEN`, nhưng sort mặc định để chạy API phải được chốt riêng.

### M2 — Khởi tạo bằng script và kiểm chứng baseline

- [x] M2.1: Đọc toàn bộ AGENTS và tài liệu bắt buộc của template/bản service sẽ kế thừa.
- [x] M2.2: Giải quyết thư mục plan-only hiện có an toàn: kiểm kê toàn bộ nội dung, sao lưu và kiểm tra bản sao; tạm di chuyển nguyên thư mục sang staging ngoài `services/` để target không tồn tại. Không xóa hoặc ghi đè nội dung chưa kiểm tra.
- [x] M2.3: Chạy dry-run rồi instantiate bằng script từ repo root, với package đã chốt:

```powershell
./scripts/create-service.ps1 -Name search-service -Package com.tutornet.search -DryRun
./scripts/create-service.ps1 -Name search-service -Package com.tutornet.search
```

- [x] M2.4: Đưa `PLAN.md` và tài liệu đã bảo toàn về service mới; đối chiếu checksum/nội dung, không ghi đè file sinh ra nếu chưa review. Script hiện từ chối target đã tồn tại, kể cả có mỗi PLAN; không chạy trực tiếp rồi bỏ qua lỗi.
- [x] M2.5: Kiểm tra artifact/package/application name, capability vẫn tắt và template metadata được xử lý theo script; chưa thêm business feature.
- [x] M2.6: Chạy build gate của service baseline và ghi bằng chứng; lỗi kế thừa được báo đúng nguồn, không sửa template chỉ để giải quyết nhu cầu riêng Search.

**Hoàn thành khi:** service sinh từ script, tài liệu kế hoạch còn nguyên, baseline verify đạt và không có đăng ký deployment tự động.

### M3 — Store, mapping và adapter nền tảng

**Bằng chứng local:** PostgreSQL, ES, schema/5 index, nested query, revision update, alias và ES unavailable đều đã chạy integration test. M3.5 còn mở cho fault injection PostgreSQL down và cấu hình readiness khi triển khai.

- [x] M3.1: Thêm Elasticsearch dependency/config và outbound port theo lựa chọn M1; kiểm tra cấu hình thiếu/sai phải có lỗi rõ.
- [x] M3.2: Tạo mapping có version cho Tutor và Opportunity; test quan hệ nested, null, precision, enum và field whitelist.
- [x] M3.3: Tạo migration `search_index_rebuilds`, Flyway location và persistence adapter; test fresh DB, constraints/indexes và concurrency active job.
- [x] M3.4: Viết adapter index/read/partial update/alias; test với Elasticsearch thật trong môi trường test, không chỉ mock Java client.
- [ ] M3.5: Cấu hình health/metrics và timeout; xác định dependency readiness theo vai trò query/worker. Test ES down và PostgreSQL down không để worker báo thành công giả.

**Hoàn thành khi:** schema/mapping tái tạo được, adapter đọc/ghi đúng trên store thật, gate service đạt.

### M4 — Đồng bộ Tutor theo từng nguồn

**Bản local:** 4 source fragment versioned và consumer draft đã chạy qua Kafka thật. Adapter Profile notification theo contract hiện có đã kiểm tra bằng unit test và HTTP source mô phỏng; credential/producer/account invalidation thật vẫn GAP-01/02/07. Skill chỉ index ID theo capability; taxonomy labels/rename cần owner đưa full fragment mới. Không dùng bulk ES. M4.6 chưa đóng toàn bộ vì chưa chạy broker restart/DLT publish failure và legacy hai request đồng thời qua Kafka.

- [ ] M4.1: Thực hiện credential + Profile snapshot adapter theo contract M1; test timeout, denied, private và missing user.
- [ ] M4.2: Consume Profile notification; upsert/ẩn đúng, không ghi đè các phần dữ liệu owner khác.
- [ ] M4.3: Thêm Skill capability/taxonomy projection; rename/deactivate taxonomy và remove capability được phản ánh theo contract.
- [x] M4.4: Thêm Scheduling availability và Review reputation; test thiếu dữ liệu khác với rỗng hợp lệ.
- [ ] M4.5: Thực hiện luồng account/visibility invalidation và reconciliation đã chốt ở GAP-07.
- [ ] M4.6: Test duplicate/out-of-order, concurrent source updates, hai snapshot response ngược thứ tự, bulk partial failure, crash/restart và DLT replay.

**Hoàn thành khi:** sửa dữ liệu của từng owner được phản ánh vào projection với evidence; Tutor private/disabled không bị event đến muộn làm xuất hiện lại. Nếu dùng producer mock, ghi `DONE — MOCKED` cho phần test tương ứng, chưa đóng gap tích hợp thật.

### M5 — API tìm Tutor

**Bằng chứng:** 7 filter, AND/OR, cùng nested element, validation, JWT/role, empty/page/sort và no fan-out đã qua HTTP integration + Postman. Offset pagination không cam kết snapshot giữa trang; không có cursor hết hạn để test.

- [x] M5.1: Implement inbound port/use case/controller và query adapter theo contract; auth ở backend.
- [x] M5.2: Hoàn thiện đủ 7 nhóm filter, các tổ hợp, empty result, validation và sort/pagination đã chốt.
- [x] M5.3: Test tình huống dễ sai: ghép chéo môn/lớp, rate khác đơn vị, khung giờ khác ngày, Tutor chưa review, private/disabled, cursor hết hạn nếu có.
- [x] M5.4: Contract test/Postman examples: có kết quả, rỗng, input sai, thiếu/sai token, thiếu quyền, ES unavailable.
- [x] M5.5: Chứng minh request search không gọi Profile/Skill/Scheduling/Review/Marketplace; client mở detail qua owner bằng ID kết quả.

**Hoàn thành khi:** AC-02 đạt positive/negative cases, toàn bộ filter bắt buộc được xác nhận trên dữ liệu có nguồn rõ ràng. Demo chỉ filter Profile không được gọi là hoàn thành FR-05.

### M6 — Pipeline và API tìm Opportunity

**Bản local:** source draft, OPEN/expiry và close/delete rồi replay revision cũ đã test. M6.2 chưa đóng việc xác nhận với Marketplace thật; M6.4 là E2E Accept ở owner, chưa có producer/service trong checkout để chạy.

- [x] M6.1: Consume/snapshot Marketplace theo contract; create/update/close/delete/expiry theo lifecycle đã thống nhất.
- [ ] M6.2: Implement API và filter đã được owner xác nhận; bắt buộc `OPEN` ở phía server, caller không được bỏ điều kiện này.
- [x] M6.3: Test Tutor được tìm, actor thiếu quyền bị từ chối, empty/invalid input, update cũ sau close, delete rồi replay.
- [ ] M6.4: Test flow Accept Offer tại Marketplace → event → Opportunity bị loại khỏi Search; không tạo logic Accept ở Search.
- [x] M6.5: Bổ sung OpenAPI/Postman và evidence không có runtime fan-out.

**Hoàn thành khi:** API đủ scope FR-06 về discovery, lifecycle projection đúng và command vẫn được owner revalidate.

### M7 — Rebuild và vận hành khôi phục

**Bằng chứng local:** full export cả hai loại, nhiều page, live update mới thắng snapshot cũ, một job/worker, failed live target, source lỗi/timeout/HTML/cursor lặp, reconcile trước/sau alias swap, và phục hồi sau mất serving index. M7.4/5 chưa đóng toàn bộ fault matrix: chưa kill process/broker/DB tại từng ranh giới, chưa kiểm retention/watermark owner thật. Không có bulk endpoint trong implementation.

- [x] M7.1: Implement API/worker và state transition §6/9, concurrency một job active cho mỗi index type.
- [x] M7.2: Bootstrap từ nguồn đầy đủ cho Tutor và Opportunity; phân biệt rebuild-from-source với reindex-from-old-index.
- [x] M7.3: Implement catch-up/cutover/reconcile bằng cơ chế M1; không bỏ qua event vì dedup thuộc generation cũ.
- [ ] M7.4: Failure test tại backfill, bulk item, catch-up, trước/sau alias swap, trước/sau commit metadata; restart không chạy hai worker hợp lệ cùng job.
- [ ] M7.5: Test nguồn down, Kafka retention không đủ, snapshot bị thay đổi trong scan, delete/private/close đúng lúc rebuild; không swap target chưa đủ điều kiện.
- [x] M7.6: Viết runbook trigger/status/retry/DLT/reconcile/cleanup, quyền vận hành, xử lý rollback an toàn và bảo toàn index đang phục vụ.

**Hoàn thành khi:** mất index có thể phục hồi từ nguồn theo điều kiện đã chốt; metadata đúng trạng thái quan sát được; không mất update trong cutover đã kiểm thử.

### M8 — Nghiệm thu và bàn giao

**Phạm vi nghiệm thu được duyệt:** Search thật với nguồn mô phỏng. M8.2 còn phần owner thật; M8.3 mới là smoke 50 request HTTP đồng thời trên fixture nhỏ, chưa phải benchmark 50 user với dataset/mix đại diện và resource/projection-lag metrics. M8.4 phụ thuộc E2E owner thật. M8.6 không triển khai hạ tầng trong lượt này.

- [x] M8.1: Chạy toàn bộ build gate; ghi số tests, failures/errors/skips và môi trường thực tế.
- [ ] M8.2: Chạy Search thật với dependency mock có contract để thử lỗi/timing; sau đó chạy tích hợp với các owner thật sẵn sàng, ghi riêng hai loại evidence.
- [ ] M8.3: Chạy load target khoảng 50 user đồng thời, có dataset và filter mix đại diện; đo lỗi, throughput, latency, resource usage và projection lag. Không thêm SLA p95/p99 chưa duyệt.
- [ ] M8.4: Chạy phần Search trong E2E AC-12: Profile → Search → detail/Offer ở owner → Accept → đóng Opportunity; Review cập nhật rating ở Search.
- [x] M8.5: Hoàn thiện README, env example không secrets, OpenAPI/Postman, mapping/schema docs, rebuild runbook và báo cáo verification.
- [ ] M8.6: Nếu cần triển khai, lập đầu việc riêng chỉ cho target đã sẵn sàng và có ủy quyền hạ tầng; Gateway cần ADR riêng. Không tạo Compose/Kubernetes/Helm production trong bước lập kế hoạch.

**Hoàn thành khi:** các điều kiện §12 có evidence phù hợp, gap bắt buộc đã đóng hoặc được người dùng chấp nhận rõ là deferred; không kết luận full baseline nếu integration thật còn bị chặn.

## 12. Ma trận nghiệm thu cần dùng khi implement

| Mã test | Kịch bản bắt buộc | Điều kiện đạt | Liên hệ |
|---|---|---|---|
| T01 | Từng filter Tutor và các tổ hợp | Chỉ trả document thỏa đúng điều kiện | AC-02 |
| T02 | Không có kết quả | Response rỗng đúng schema, không lỗi | UC-02 |
| T03 | Capability/rate/time slot nhiều phần tử | Không match chéo phần tử | AC-02 |
| T04 | Biên giá, đơn vị tiền, timezone, null rating | Theo semantics contract, không tự quy đổi | FR-05 |
| T05 | Sort/phân trang trên dữ liệu trùng sort key, update giữa trang | Đúng cam kết pagination đã chọn; cursor lỗi rõ nếu có | API contract |
| T06 | Anonymous/sai audience/hết hạn/thiếu quyền/internal user token | Từ chối và không tạo job hoặc lộ dữ liệu | AC-11 |
| T07 | Private/disabled/mất role và event đến muộn | Không resurrect Tutor public | AC-11, GAP-07 |
| T08 | Opportunity create/update/close/delete/expiry | Chỉ `OPEN` eligible được trả; close không bị event cũ đảo ngược | FR-06 |
| T09 | Event trùng, restart sau ES write trước offset commit | Kết quả cuối đúng, không nhân đôi document/effect | AC-14 |
| T10 | Nhiều owner/snapshot HTTP hoàn tất ngược thứ tự | Không mất phần dữ liệu owner khác hoặc ghi lùi revision | AC-14 |
| T11 | ES/HTTP tạm lỗi, poison event, DLT publish lỗi | Retry/DLT/ack đúng; không mất record âm thầm | AC-14 |
| T12 | Search khi owner nghiệp vụ down | Không gọi fan-out; phản hồi theo trạng thái ES và auth đã chốt | AC-15 |
| T13 | ES unavailable, timeout/partial shard failure | Lỗi theo contract; không dùng danh sách rỗng giả thành công | API contract |
| T14 | Hai rebuild cùng loại và hai worker cạnh tranh | Một job/claim hợp lệ theo policy, không swap chồng nhau | Rebuild |
| T15 | Backfill + thay đổi live + alias swap | Không bỏ sót create/update/delete/private/close; verify trước swap | Rebuild |
| T16 | Crash trước/sau alias swap, metadata commit thất bại | Reconcile được alias và DB; không báo trạng thái sai hoặc mất index phục vụ | Rebuild |
| T17 | Full rebuild khi index cũ mất, thiếu retention hoặc nguồn export lỗi | Thành công từ nguồn đủ hoặc thất bại rõ; không báo full khi thiếu dữ liệu | REQ-08 |
| T18 | Schema và dependency rules | Không cross-DB/FK/import entity owner; domain thuần; controller qua port | AC-13 |
| T19 | Load khoảng 50 user đồng thời | Có báo cáo stability/error/data consistency; không gán SLA tự nghĩ | AC-15 |
| T20 | E2E có owner thật | Search phản ánh trạng thái owner; detail/command revalidate tại owner | AC-12 |

Build gate sau khi có service, chạy **trong `services/search-service/`** với JDK theo baseline và Docker cho integration tests:

```bash
bash ./mvnw -U -B -ntp clean verify
```

Windows dùng `./mvnw.cmd -U -B -ntp clean verify`. Gate kế thừa gồm unit test, ArchUnit, Spotless, JaCoCo instruction coverage tối thiểu 60%, Failsafe integration lifecycle và SBOM theo [verification của template](../../spring-backend-microservice-template/docs/testing/verification.md). Kiểm tra cả integration skip; Docker thiếu phải ghi `NOT_RUN`, không hạ gate hoặc mock store thật để gọi là PASS.

Evidence lưu trong `docs/search/verification.md`: ngày, revision/baseline, lệnh, phiên bản runtime/store, dataset, kết quả, dependency mock/live và giới hạn còn lại. Khi chạy HTTP integration qua mock, dùng workflow Postman simulation phù hợp nếu công cụ khả dụng; build/test thuần Java và store Testcontainers vẫn kiểm chứng phần tương ứng. Không publish/rebind workspace Postman của repo chỉ để tạo kế hoạch Search.

## 13. Quyết định còn mở cần hỏi đúng thời điểm

Không cần trả lời toàn bộ bảng này để đọc hoặc duyệt kế hoạch. Cần chốt từng quyết định trước phần implementation phụ thuộc vào nó.

| Mã | Nội dung cần chốt | Người/nhóm quyết định | Chặn mốc |
|---|---|---|---|
| Q01 | Phạm vi đầy đủ Tutor + Opportunity | **Đã được người dùng xác nhận** | Đã đóng |
| Q02 | Sort mặc định; có cần từ khóa tiếng Việt; ranking business nếu có | Người dùng/BA + frontend | M1/M5/M6; ranking nâng cao có thể deferred |
| Q03 | Semantics giá, lịch, nhiều filter, Tutor unrated | **Người dùng duyệt quy tắc đề xuất cho bản đầu** | Đã áp dụng và test |
| Q04 | Credential worker, quyền query/rebuild, token revocation và luồng account invalidation | Identity + Profile + Search | M1/M4/M5/M7 |
| Q05 | Contract event/snapshot/export, source revision và delivery coverage | **Người dùng duyệt triển khai draft/mock**; owner thật còn GAP | Bản mock đã làm; tích hợp thật chờ owner |
| Q06 | Độ trễ projection chấp nhận được, cách hiển thị stale/missing data | Người dùng/BA + Search | M1/M8; không tự đặt SLA |
| Q07 | Rebuild resume hay restart; checkpoint/lease, retention và rollback | Bản local chọn reconcile/fail/restart; giữ index cũ, không auto rollback | Production retention/rollback chờ vận hành |
| Q08 | Baseline template, ES/client version, môi trường test và người phụ trách từng mốc | Nhóm phát triển | M2/M3 |
| Q09 | Deadline, thứ tự bàn giao và hạ tầng mục tiêu nếu triển khai | Người dùng/nhóm phát triển | Lập lịch và deployment riêng |

## 14. Cách cập nhật tiến độ ở các lượt làm tiếp theo

1. Chọn một đầu việc cụ thể, ví dụ `M3.2`; kiểm tra contract/gap liên quan trước khi code.
2. Ghi `DOING`, người phụ trách, file/layer dự kiến và đầu ra cần đạt.
3. Thực hiện thay đổi nhỏ trong đúng owner; test hành vi và negative case liên quan.
4. Chạy gate của component; ghi bằng chứng và giới hạn, đánh dấu checkbox sau khi đạt.
5. Nếu bị chặn, ghi gap + thông tin/owner cần bổ sung + việc độc lập còn làm được; không sửa service khác tự động.
6. Cập nhật bảng mốc, nhật ký và bước tiếp theo. Không commit/push nếu chưa được yêu cầu.

| Ngày | Mục | Trạng thái | Bằng chứng / kết quả | Bước tiếp theo |
|---|---|---|---|---|
| 27/10/2026 | M0 | `DONE` | Đã đọc DOCX, ảnh ERD, governance, Profile/Identity contracts/source; người dùng chọn đủ Tutor + Opportunity; tạo `PLAN.md` | M1: chốt semantics, auth và nguồn snapshot/export |
| 27/10/2026 | Build/test Search | `NOT_RUN` | Chỉ có tài liệu kế hoạch; chưa có ứng dụng/Maven project để build | Chạy baseline gate sau M2 |

Mẫu nhật ký cho đầu việc mới:

```text
Mã đầu việc:
Người phụ trách:
Trạng thái:
Đầu ra/file đã đổi:
Contract/quyết định đã dùng:
Lệnh kiểm tra + kết quả + nơi lưu evidence:
Dependency: mock hay live:
Gap/rủi ro còn lại:
Bước tiếp theo:
```

## 15. Kết quả implementation trong phạm vi Search

| Phần | Đầu ra hiện có | Evidence |
|---|---|---|
| API/query | Tutor đủ 7 nhóm; Opportunity OPEN/unexpired; auth JWT; ProblemDetail | `SearchServiceIT`, OpenAPI, Postman collection |
| Projection | 5 draft topics; per-owner revision; duplicate/reorder/tombstone; retry/DLT | Kafka + ES thật trong integration test; `SearchConsumersTest` |
| Dữ liệu | Strict mapping v1; bảng vận hành đúng 12 cột, 3 index ERD + PK/unique active | `SearchServiceIT.exactOperationalSchemaAndOptionalCapabilitiesRemainIsolated` |
| Rebuild | Export từ source, live dual-write, alias swap, exclusive worker, recovery; bootstrap mới khi mất alias | `SearchServiceIT`, runbook |
| Tích hợp | 5 owner HTTP mock; Profile public snapshot compatibility | Postman simulation NDJSON, request counters, source failure tests |
| Bàn giao | README, env example, OpenAPI, collection/examples, runbook, design và verification | Trong chính service; không publish contract root |

Việc còn lại ngoài bản mô phỏng: GAP-01…08 cần owner, đặc biệt cấp/luân chuyển service credential,
source revision/export và account visibility delivery; E2E Profile → Search → Offer/Accept → close;
load đại diện, freshness/retention và fault injection vận hành. Không cần sửa Identity để nghiệm thu
bản local đã được người dùng chọn. Các checkbox kết hợp yêu cầu thật hoặc fault case chưa chạy
được giữ mở có chủ đích; không diễn giải DONE bản local là hoàn thành tích hợp hệ thống.

### Nhật ký triển khai 28/10/2026

| Mục | Trạng thái | Kết quả / việc tiếp theo |
|---|---|---|
| M1/M2 | DONE bản local | Người dùng duyệt semantics + draft/mock; instantiate bằng script, bảo toàn PLAN, baseline gate 149 tests đạt |
| M3/M5 | DONE bản local | Mapping/schema/adapters và API 7 filter; auth/errors/empty/page/sort/no fan-out qua HTTP thật |
| M4/M6 | DONE mock; live BLOCKED | 5 draft event source và Profile compatibility; GAP-01…07 cần owner thật |
| M7 | DONE bản local | Full export, dual-write, failed target, alias recovery và phục hồi sau mất serving index; runbook đã viết |
| M8.1/M8.5 | DONE | Gate cuối: 150 unit/architecture + 30 integration, 0 failure/error/skip; JaCoCo theo verification; Postman 8 requests/17 assertions đạt |
| M8.2/M8.3/M8.4 | PARTIAL / NOT_RUN thật | Mock/failure tests + smoke 50 request đạt; benchmark đại diện và E2E owner thật chưa chạy |
| Bảo toàn scope | DONE | Đối chiếu 834 checksum ngoài Search, 0 thay đổi; không sửa Identity; không commit/push/deploy |

Bàn giao hiện hành: [README](README.md), [verification](docs/search/verification.md),
[runbook](docs/search/runbook.md), [OpenAPI](docs/search/openapi.yaml). Công việc tiếp theo
cần owner cung cấp contract nguồn/credential và môi trường E2E; các test vận hành chưa
chạy được liệt kê cụ thể trong verification, không tính nhầm là đã PASS.
