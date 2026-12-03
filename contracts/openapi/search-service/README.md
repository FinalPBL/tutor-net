# Search Service — API contract v1

Trạng thái: **DRAFT_FOR_TEAM_REVIEW**, ngày 25/11/2026. Đây là đề xuất để nhóm
thống nhất giao tiếp; chưa phải xác nhận các producer/export nguồn đã triển khai.
[OpenAPI 3.1](search-service-v1.yaml) là bản contract chia sẻ cho client và reviewer.
Không có thay đổi runtime, route Gateway hoặc cấp quyền service đi kèm tài liệu này.

## 1. Nguồn và cách sử dụng


| Tài liệu | Phần đối chiếu | Kết luận áp dụng cho Search |
|---|---|---|
| Messaging Service.docx | §12.3 BR-MS-02/04/05; §12.4 | Không index chat, ciphertext, thiết bị hoặc key envelope; kết quả tìm kiếm không cấp quyền chat. Messaging tự kiểm tra eligibility với owner. |
| Notification Service.docx | §14.3; §14.4.4 | Search không sở hữu inbox/push và không phát notification cho mỗi lần tìm kiếm. Không dùng event Notification thay cho snapshot nghiệp vụ. |
| Skill Service.docx | FR-SK-06/07/08/13; BR-SK-03; §7.4.4 | Subject/Grade/Skill thuộc Skill; giữ cặp môn–lớp và xử lý tập rỗng là xóa. Snapshot `search.skills.v1` là kế hoạch, không phải producer đã chạy. |
| Subscription & Entitlement Service.docx | BR-SB-01/02; §15.4 | Chưa có entitlement/quota tìm kiếm được chốt; không thêm FREE/PLUS/PRO, paid boost hoặc reserve quota vào Search API. |
| Tutoring Marketplace Service.docx | FR-MP-01/15/17; BR-MP-01/08/09; §10.4.4 | Chỉ index Opportunity OPEN; owner kiểm tra Submit/Accept. `search.opportunity.v1` là kế hoạch. Còn gap trường dữ liệu và delivery. |

SRS đã review trước đó cung cấp FR-05 (7 nhóm filter Tutor), phần discovery FR-06,
UC-02, BR-11/12/13 và AC-02/11–15. Năm DOCX này không mô tả nguồn Profile,
Scheduling hoặc Review; không suy diễn rằng chúng đã đủ contract chỉ từ các DOCX.

Đã đối chiếu thêm source các nhánh được fetch trong phiên làm việc:

| Nhánh | Commit | Lưu ý so với DOCX |
|---|---|---|
| origin/feat/profile-service | bafdfdd47d4566c2ec994f61fcaeea887df582b5 | Profile notification + snapshot được Search hỗ trợ; không nằm trong năm DOCX. |
| origin/feat/skill-service | 8f6c280fe85e1f832179c4d2309467e4bd5d2dce | Đã có role guard/relationship; event hiện là invalidation `skill.events`, khác snapshot dự kiến trong DOCX. |
| origin/feat/marketplace-service | 7b5c4c141f5ecd62dd9e8aaed19ebb66beb9985a | Đã có PUT sửa Opportunity; DOCX còn ghi PATCH kế hoạch và nội dung cố định. Tên event thực tế có tiền tố marketplace, khác tên viết tắt trong DOCX. |

Source Search hiện tại quyết định phần “đã triển khai”; DOCX quyết định các yêu cầu
và đề xuất cần review. Không tự thay API nguồn cho khớp bản dự thảo.

## 2. Phạm vi, quyền và quy ước

Search sở hữu public read projection trên Elasticsearch và tiến độ rebuild trên
PostgreSQL riêng. Không sở hữu hồ sơ, taxonomy, lịch, reputation, Opportunity,
Offer, Learning Relationship, chat, notification hoặc quota nghiệp vụ nguồn.

- Base URL local: `http://localhost:8080`; production/Gateway URL theo triển khai.
- Bearer JWT được xác minh RS256/JWKS, issuer, audience cấu hình (mặc định
  `tutornet-api`), hạn dùng; Identity access token có `typ=at+jwt` được hỗ trợ.
- Query kiểm tra role từ JWT đã xác minh. Không nhận actor hoặc role từ body.
  `/internal` vẫn kiểm tra token, scope và allowlist client, không mặc định tin cậy.
- Thành công trả DTO trực tiếp, không có `data/success` envelope. JSON UTF-8;
  UUID cho ID; thời gian ISO-8601 có UTC/offset, dữ liệu chuẩn hóa UTC.
- Lỗi `application/problem+json`: type, title, status, detail, instance, code,
  timestamp, requestId; correlationId/traceId có thể có. Không trả secret/stacktrace.
- `SEARCH_ENABLED` và Kafka/mode nguồn phải được cấu hình rõ. Contract không
  tuyên bố API luôn có sẵn khi tính năng bị tắt hoặc dependency chưa triển khai.

## 3. Danh mục API

| Mã | Method / endpoint | Quyền | Thành công | Trạng thái |
|---|---|---|---|---|
| API-SR-01 | GET `/api/v1/search/tutors` | LEARNER | 200 TutorPage | Đã triển khai; dữ liệu nguồn thật chưa nghiệm thu |
| API-SR-02 | GET `/api/v1/search/opportunities` | TUTOR | 200 OpportunityPage | Đã triển khai với projection draft |
| API-SR-03 | POST `/internal/v1/search/index-rebuilds` | Scope `search.rebuild` + client_id allowlist | 202 RebuildJob + Location | Đã triển khai; cần export/version nguồn |
| API-SR-04 | GET `/internal/v1/search/index-rebuilds` | Như trên | 200 mảng RebuildJob | Đã triển khai |
| API-SR-05 | GET `/internal/v1/search/index-rebuilds/{id}` | Như trên | 200 RebuildJob | Đã triển khai |

Health thuộc nền tảng, không phải API tìm kiếm nghiệp vụ. Không thêm API tạo/sửa
Tutor, tạo Opportunity/Offer, mở chat hoặc push vào Search. Chi tiết schema,
requestBody, response và status nằm trong OpenAPI cùng thư mục.

## 4. Contract truy vấn

| Tham số | Tutor | Opportunity | Quy tắc |
|---|---|---|---|
| subjectId | Có | Có | UUID Subject; lặp tối đa 50 giá trị |
| gradeId | Có | Có | UUID Grade; lặp tối đa 50 giá trị |
| areaId | Có | Có khi nguồn đã chuẩn hóa | UUID teaching area; lặp tối đa 50; không tự đổi province/district thành UUID |
| mode | Có | Có | ONLINE hoặc OFFLINE; không nhận BOTH trong query |
| minPrice, maxPrice | Có | Có theo budget projection | ≥ 0, min ≤ max, biên bao gồm; tối đa 12 số nguyên + 2 số thập phân |
| currency, billingUnit | Có | Có khi nguồn đủ dữ liệu | Đi cùng nhau; bắt buộc khi lọc giá/sort giá. ISO currency hợp lệ; HOUR/SESSION/MONTH; không quy đổi ngầm |
| availableFrom, availableTo | Có | Có theo preferredWindows projection | Đi cùng nhau, from < to; một window chứa trọn khoảng yêu cầu |
| minRating | Có | Không | 1–5; nguồn thiếu/unrated không khớp |
| page | Có | Có | Mặc định 0, ≥ 0 |
| size | Có | Có | Mặc định 20, 1–100; `(page + 1) * size ≤ 10000` |
| sort | id, price_asc, price_desc, rating_desc | id, newest | Mặc định id; ID tăng dần làm tie-breaker |

AND giữa các nhóm; OR giữa ID lặp trong một nhóm. Subject và Grade phải khớp trong
cùng capability; amount/currency/unit phải thuộc cùng rate; start/end thuộc cùng
window. Giá sort là **minimum matching rate** của mỗi Tutor cho cả asc/desc, rồi
sort tăng/giảm theo giá đó; không tự chọn rate khác đơn vị hoặc ngoài khoảng lọc.

Currency/unit được gửi dù không có min/max vẫn lọc theo rate phù hợp. Rating thiếu
xếp cuối khi sort rating. Không tự gán điểm 0. `newest` chỉ cho Opportunity;
`minRating`, sort rating/price bị từ chối trên Opportunity. Query không nhận `q`,
`skillId`, DSL, index name, ranking weight hoặc subscription plan.

Tham số không biết, giá trị trống, scalar lặp, UUID/enum/time sai hoặc range vượt
giới hạn trả 400. ID hợp lệ về cú pháp nhưng không có projection khớp trả 200 rỗng;
Search không gọi Skill để xác minh sự tồn tại trong mỗi request.

```http
GET /api/v1/search/tutors?subjectId=00000000-0000-4000-8000-000000000010&gradeId=00000000-0000-4000-8000-000000000011&mode=ONLINE&maxPrice=200000&currency=VND&billingUnit=HOUR&minRating=4&page=0&size=20
Authorization: Bearer <learner-access-token>
Accept: application/json
```

Response `{items, page, size, hasNext}`. Không có total/totalPages. `hasNext` chỉ
phản ánh khả năng đọc tiếp trong cửa sổ 10.000; không hứa còn truy cập được mọi kết
quả bên ngoài cửa sổ. Offset pagination đọc dữ liệu hiện hành; thay đổi index giữa
hai request có thể làm lặp/bỏ sót item, không có snapshot xuyên trang.

TutorCard chứa `id` (userId), `profile` và các fragment `skills`, `availability`,
`reputation` nếu đã đến. Fragment thiếu không tương đương giá trị rỗng từ owner.
Notification adapter Skill giữ teachingPairs; skillIds độc lập của Tutor không
được tự gắn vào từng capability. Chưa có filter skillId trong contract này.

OpportunityCard chứa ID và projection công khai: title, subjectId, gradeId, areaIds,
modes, budget, preferredWindows, createdAt, expiresAt nếu có. Chỉ trả status OPEN
và chưa hết hạn theo projection hiện hành. Status không nằm trong public card;
client không dùng sự xuất hiện trong Search để kết luận Offer chắc chắn được nhận.

Từ card, client mở detail tại Profile/Marketplace bằng ID. Submit/Accept, kiểm tra
hồ sơ/quota và quyền chat đều do owner kiểm tra lại. Search không fan-out đồng bộ
đến các owner trong mỗi query. Có thể tạm thấy dữ liệu cũ khi event chưa đến; chưa
có SLA độ trễ đồng bộ hoặc immediate token revocation được thống nhất.

## 5. Rebuild và lỗi

POST body `{"indexType":"TUTORS"}` hoặc `{"indexType":"OPPORTUNITIES"}`. Server
tự chọn generation, không nhận index name tùy ý. Cùng indexType chỉ có một job active.
GET list nhận indexType/status tùy chọn, page mặc định 0 (0–10000), size mặc định
20 (1–100); trả mảng. Không áp giới hạn cửa sổ query 10.000 cho danh sách job.

Lifecycle: QUEUED → RUNNING → VERIFYING → SWITCHING → SUCCEEDED; lỗi → FAILED.
202 chỉ có nghĩa đã nhận job; client theo dõi Location để biết kết quả. Không tự
retry POST sau timeout: tra list active trước vì endpoint chưa có idempotency replay.
Không có API cancel. `processedDocuments` là số document trong target theo lần
đếm hiện hành, không phải số event hoặc phần trăm hoàn thành; errorMessage là mã
lỗi vận hành được rút gọn. Bản ghi đầy đủ mô tả bởi schema RebuildJob.

| HTTP | Code/tình huống |
|---|---|
| 400 | VALIDATION_ERROR hoặc mã lỗi parser/platform tương ứng; query/body sai |
| 401 | UNAUTHORIZED; thiếu/sai/hết hạn token, có WWW-Authenticate Bearer |
| 403 | FORBIDDEN; sai role hoặc client/scope vận hành |
| 404 | REBUILD_NOT_FOUND trên GET job; query không có kết quả vẫn 200 |
| 409 | REBUILD_ACTIVE; đã có job active cùng loại |
| 503 | ELASTICSEARCH_UNAVAILABLE, SEARCH_INCOMPLETE; không giả trả 200 rỗng khi ES lỗi |
| 503 | SOURCE_EXPORT_NOT_CONFIGURED, PROFILE_EXPORT_VERSION_REQUIRED, SKILL_EXPORT_VERSION_REQUIRED hoặc REBUILD_DATABASE_UNAVAILABLE trên vận hành |
| 500 | INTERNAL_ERROR cho lỗi ngoài dự kiến |

GET có thể retry có backoff khi 503. 400/401/403 cần sửa request/credential/quyền;
không retry vô hạn. POST rebuild chỉ được bật khi owner cung cấp stable export và
revision; notification compatibility không đủ để chứng minh full rebuild an toàn.

## 6. Contract nguồn và điểm cần nhóm thống nhất

Đặc tả HTTP trên là API do Search cung cấp. Event Kafka không phải REST endpoint.
Các bản draft payload/export chi tiết hiện có ở
[integration-contracts](../../../services/search-service/docs/search/integration-contracts.md).
Bảng dưới dùng để review với owner, không tuyên bố tạo thêm API bên owner.

| Nguồn | Đã biết | Cần thống nhất/triển khai |
|---|---|---|
| Profile | profile.events.v1 invalidation + GET internal snapshot | Credential/rotation; revision/export; lock/role-removal notification đầy đủ |
| Skill | DOCX §7.4.4 đề xuất search.skills.v1 / search.skills.snapshot; code hiện có skill.events invalidation + GET capability | Chọn mode triển khai; revision/export; quan hệ skillIds độc lập với teachingPairs; xử lý taxonomy INACTIVE |
| Marketplace | DOCX §10.4.4 đề xuất search.opportunity.v1; code hiện có một số offer/cancel events | Snapshot cho mọi create/update/close/cancel; mapping và stable export; xem gap bên dưới |
| Scheduling | Không có tài liệu nguồn trong 5 file | Availability concrete UTC windows, recurrence/exception/timezone, event/version/export |
| Review | Không có tài liệu nguồn trong 5 file | averageRating/reviewCount, unrated, update/delete, version/export |
| Subscription | Chưa có entitlement tìm kiếm | Không hard-code quota/gói/ranking; thay đổi này cần contract riêng sau khi BA chốt |
| Messaging/Notification | Không sở hữu dữ liệu discovery | Không index chat hoặc notification; không thêm phụ thuộc query |

**BACKEND_CONTRACT_GAP — Marketplace:**

- Required: Search thấy Opportunity mới/sửa, loại CLOSED/CANCELLED và có filter đúng.
- Existing: nguồn dùng province/district text, feeAmount/feeUnit không có currency,
  weekday/local-time + expectedStartDate không có timezone; title tối đa 255.
- Missing: Search hiện nhận UUID areaIds, Rate có currency, UTC preferredWindows,
  lifecycle draft không có CANCELLED (title đã nâng lên 255 cho khớp owner); create/update chưa phát
  event snapshot/version; list OPEN mutable không phải stable export.
- Proposed: owner thống nhất mã khu vực, currency, timezone/recurrence, revision,
  stable export và delivery mọi lifecycle; thống nhất CANCELLED → tombstone và giới
  hạn title. Không cắt title, đoán VND, tạo UUID từ text hay đổi giờ ngầm.

Payload draft đang được consumer Search chấp nhận: `{id, revision, snapshot}`,
revision nguyên dương tăng theo owner/entity; cùng revision phải cùng full fragment.
Envelope có eventId/eventType/eventVersion=1/occurredAt/producer, key=entity ID.
Các topic draft: search.profile.v1, search.skills.v1, search.availability.v1,
search.reputation.v1, search.opportunity.v1. Đây là proposal hiện hữu để owner review,
chưa phải event schema đã được nhóm phê duyệt. Không sửa event nguồn chỉ vì DOCX
viết tên rút gọn khác code. Không dùng occurredAt/updatedAt như monotonic revision.

## 7. Traceability và nghiệm thu

| Tiêu chí | Contract/bằng chứng yêu cầu |
|---|---|
| FR-05 / AC-02 | API-SR-01, 7 filter, tổ hợp, same-element match, empty result |
| FR-06 discovery | API-SR-02, OPEN/closed/cancel/expiry projection, owner revalidation |
| UC-02 | JWT Learner → query → danh sách → dùng ID mở Profile |
| BR-11 / AC-13 | Read model; không ghi business state nguồn, không đọc database nguồn |
| BR-12/13 | Không tự đặt quota/ranking; không dùng Subscription để suy diễn chính sách |
| AC-11 | 401/403 backend, negative role/client/scope tests |
| AC-14 | Duplicate/reordered event, tombstone, timeout, retry/DLT, rebuild recovery |
| AC-15 | Không fan-out owner; load khoảng 50 user với dữ liệu đại diện, chưa tự đặt SLA p95 |

Build gần nhất của Search trước tài liệu: 188 tests đạt; HTTP owner dùng simulation.
Không coi các test đó là E2E owner thật hoặc chứng minh mọi mục DOCX “Kế hoạch” đã có.
Contract draft cần owner review các gap ở mục 6 và kiểm thử tích hợp thật trước khi
chuyển trạng thái approved. Không cần ADR breaking-change cho việc ghi lại API hiện
có; nếu thay đổi shape/semantics đã dùng, giữ phiên bản cũ và áp quy trình ADR/version.

## 8. Bảo trì và kiểm tra

Bản chia sẻ này được khởi tạo từ service-local OpenAPI, giữ nguyên path/schema/runtime
semantics và bổ sung nguồn, mô tả, ví dụ. Khi sửa HTTP contract, sửa bản chia sẻ trước,
đồng bộ service-local spec và Postman requests trong cùng thay đổi; không cho hai bản
tự tiến hóa độc lập. Không thay collection hiện hữu bằng collection sinh tự động làm
mất assertion. Service-local spec được giữ lại cho lint và tài liệu implementation.

```bash
postman spec lint contracts/openapi/search-service/search-service-v1.yaml --issueType=syntax
```

Các response example được kiểm tra với JSON Schema của OpenAPI; schema `$ref` nội bộ
phải phân giải được. Tài liệu này không yêu cầu build lại ứng dụng vì chỉ đổi tài liệu.

Kết quả kiểm tra 25/11/2026: Postman syntax lint không có issue; JSON Schema hợp lệ,
65 tham chiếu nội bộ phân giải được và 13 response examples hợp schema. Spec chia sẻ
và service-local đồng nhất. API có 5 operations trên 4 path templates.
