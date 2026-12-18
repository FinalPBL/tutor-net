# Search runbook

Phạm vi: Search local/prototype đã kiểm thử với nguồn mô phỏng. Cần chốt hợp đồng,
quyền, credential và vận hành với owner trước khi nối hệ thống thật. Tham khảo
[OpenAPI](openapi.yaml), [source contracts](integration-contracts.md) và
[verification](verification.md).

## Kích hoạt

- PostgreSQL riêng của Search; không dùng database Identity/Profile. Flyway luôn chạy
  core và `db/migration/search/V10__search_index_rebuilds.sql`; migration optional chỉ chạy
  khi capability tương ứng được bật.
- Elasticsearch URL và API key được cấp ngoài repo. Mapping strict, generation
  `tutors-v1-*`, `opportunities-v1-*`; read/write alias `tutors-read`,
  `opportunities-read`. Khi thiếu alias, khởi động hoặc enqueue rebuild tạo generation rỗng mới
  `*-v1-bootstrap-<uuid>` dưới lock; không dùng lại index lịch sử.
- `SEARCH_ENABLED=true`, issuer/JWKS/audience đúng môi trường. JWKS/source HTTP chỉ
  được phép loopback; môi trường khác dùng HTTPS. Không tự tạo credential ở Identity.
- `KAFKA_ENABLED=true` bật consumer draft. Cấp ACL consume cho 5 topic trong source
  contracts, cùng quyền create/publish cho DLT của Search. Topic `search.*` dùng
  `<topic>.DLT`; topic của owner dùng `search.<topic>.DLT` để không trộn lỗi với
  service khác. Khi khởi động, Search tự khai báo các DLT này qua KafkaAdmin (số
  partition/replica theo mặc định broker), nên không cần `auto.create.topics.enable`.
  Record DLT được chia partition theo key, không cần số partition khớp topic nguồn.
- `SEARCH_OPERATOR_CLIENT_IDS` là allowlist client vận hành, tách với role người dùng.
  Mỗi token phải có scope `search.rebuild`. Không coi `/internal` là vùng tin cậy.
- URL/token export được cấu hình bằng `search.sources.<source>.base-url/token`.
  Ví dụ tên biến môi trường: `SEARCH_SOURCES_PROFILE_BASEURL` và
  `SEARCH_SOURCES_PROFILE_TOKEN`. Token là bearer do hệ thống ngoài Search cấp và
  luân chuyển. Không ghi token vào source/log. Query không gọi các API này.
- `SEARCH_WORKER_ENABLED=false` có thể tạm ngừng scheduler rebuild; consumer vẫn chạy
  theo flag Kafka. Mặc định scheduler thức mỗi 5 giây, mỗi loại tối đa một worker.
- Outbox, Inbox, REST Idempotency, Cache giữ tắt. Không cần Redis cho Search query.

Security chain Search chỉ nhận route Search. Fallback DENY_ALL giữ nguyên.
Xác minh chữ ký JWT không thu hồi session tức thời; chờ contract Identity đã ghi
trong PLAN. Public visibility phụ thuộc event/snapshot từ owner.

## Theo dõi sức khỏe

`/actuator/health` tổng hợp database và indicator `searchElasticsearch` khi Search
bật. Indicator kiểm tra alias một target và primary shard của từng read index.
Inherited readiness probe chỉ biểu diễn application readiness; khi triển khai cần
cấu hình health group chứa `db` và `searchElasticsearch` cho tiến trình làm cả
projection/rebuild. Không dùng root health như bằng chứng projection đã bắt kịp owner.

Theo dõi HTTP request/error/latency từ Micrometer, consumer lag, DLT, failed jobs và
các counter trong status. Chưa đặt SLA freshness hoặc tự xuất metric projection lag
khi source không có watermark đã thống nhất. Một shard, không replica là mapping
local baseline; lựa chọn dung lượng/HA và quyền Actuator thuộc cấu hình triển khai.

## Tạo và xem rebuild

Gửi `POST /internal/v1/search/index-rebuilds` với JSON:

```json
{"indexType":"TUTORS"}
```

Hoặc `OPPORTUNITIES`. Server trả `202`, job và `Location`. Dùng token vận hành từ
secret store trong client; không chép token vào lệnh/log/tài liệu. Bộ request tại
`postman/collections/search-operations/` có ví dụ gọi.

Đọc `GET /internal/v1/search/index-rebuilds/{id}` hoặc list có filter `indexType`,
`status`, `page`, `size`. `409 REBUILD_ACTIVE` nghĩa là đã có job chưa kết thúc cho
loại đó. Khi POST bị timeout, list trước khi retry vì REST Idempotency chưa bật.
`503 SOURCE_EXPORT_NOT_CONFIGURED` nghĩa là chưa đủ API nguồn, không phải export rỗng.

State machine: `QUEUED → RUNNING → VERIFYING → SWITCHING → SUCCEEDED`, hoặc `FAILED`.

1. Nếu alias đã mất, tạo bootstrap rỗng mới; query tạm trả rỗng sau bootstrap
   cho đến khi rebuild hoàn tất. Khi ES unavailable thì trả 503, không bootstrap giả.
   Job lưu source alias hiện tại và tên generation mới trong PostgreSQL.
2. Worker claim bằng session advisory lock. Tạo target rồi commit RUNNING trước
   khi mở snapshot; mọi event tiếp theo ghi vào alias hiện hành và target active.
3. Đọc đầy đủ export từng owner. SnapshotId phải ổn định, cursor không lặp, tối đa
   500 item/page; revision từng fragment ngăn snapshot cũ ghi đè event mới.
4. Refresh/count, kiểm tra source alias chưa bị đổi. Commit SWITCHING trước alias
   swap, rồi refresh lại dưới lock chung của writers và chuyển alias bằng một
   request `_aliases`. Thành công khi đọc lại alias đúng target.
5. Ghi SUCCEEDED sau xác nhận cutover. Không xóa index cũ tự động.

`processedDocuments` là số document Elasticsearch đã refresh/count ở lần kiểm tra
thành công gần nhất, không phải số event hay tổng fragment; Tutor có thể có 4 fragment
nhưng tính một document. Khi thất bại giữa page, counter có thể thấp hơn số đã ghi.
`failedDocuments` tăng khi một lần ghi document/backfill hoặc live projection thất
bại; job dừng ngay, counter không phải tổng số document hỏng chưa thử. Lỗi mở export,
đọc page hoặc alias không tự gán thành lỗi một document. Không dùng count đơn thuần
để kết luận đủ nguồn: correctness còn phụ thuộc export và event contract.

## Lỗi, restart và retry

- Export timeout/5xx/HTML/schema sai/cursor lặp: FAILED, giữ alias cũ. Khắc phục
  source rồi tạo job mới. Không resume page/checkpoint từ job cũ.
- Live projection ghi lỗi trong lúc backfill: ghi FAILED cho target trước khi nhả
  lock và trả lỗi để Kafka retry; worker không được swap target đã bị loại.
- Poison event được chuyển DLT; event lỗi tạm thời retry có backoff, khoảng 20 giây
  tối đa mỗi vòng xử lý trước DLT. Chỉ recover khi DLT publish thành công.
- Sau process chết, worker mới lấy được session lock và reconcile job dở dang.
  Alias đã trỏ target → xác nhận count rồi SUCCEEDED. Alias còn source → FAILED,
  tạo generation mới. Không tự tiếp tục scan snapshot không còn bảo đảm còn hiệu lực.
- Nếu DB commit sau alias swap lỗi hoặc ES unavailable khi reconcile, giữ trạng thái
  chưa rõ để lần scheduler sau đọc lại alias. Không đổi FAILED khi alias thực tế đã
  cutover. Không tuyên bố ES và PostgreSQL có giao dịch nguyên tử.
- Không sửa bảng để ép SUCCEEDED, không đổi alias bằng tay khi worker/consumer còn
  ghi. Không chạy lại job terminal bằng cách chỉnh status trực tiếp.

## DLT và replay

Xem nguyên nhân, event version, producer/type, key/id và payload theo source contract.
Sửa nguồn hoặc mapping/config trước khi replay. Replay **về topic gốc với key gốc**;
revision gốc giữ nguyên nếu vẫn là cùng snapshot. Event sửa nội dung phải có revision
mới do owner cấp. Giữ eventId/trace phục vụ điều tra. Không commit/drop hàng loạt
record mà chưa xác định dữ liệu bị bỏ. Chưa có UI/HTTP DLT replay trong Search.

Hành vi duplicate/reorder được kiểm thử; Kafka restart giữa ES write và offset commit
vẫn cần event replay. DLT backlog và retention phải được giải quyết trước khi coi
projection/rebuild là đầy đủ. Full restore không dựa vào index cũ, nhưng cần tất cả
export nguồn đủ và event được giữ bền trong giai đoạn snapshot/cutover.

## Cleanup và rollback

Chỉ dọn generation FAILED/không còn tham chiếu sau khi kiểm tra mọi alias và active
job, theo thời gian giữ được vận hành duyệt. Không có endpoint cleanup tự động.
Index cũ ngừng nhận event sau cutover; đổi alias ngược có thể phục hồi dữ liệu lỗi
thời và làm sống lại hồ sơ ẩn/Opportunity đóng. Ưu tiên sửa nguồn rồi rebuild mới.
Rollback cần ngừng writers, xác định và replay đủ thay đổi vào target được chọn,
verify rồi mới đổi alias; chưa có quy trình rollback tự động đã kiểm chứng.

## Profile compatibility mode

Chỉ bật `SEARCH_LEGACY_PROFILE_ENABLED=true` với URL và service JWT có quyền
`profile.projection.read` do bên ngoài cấp. Consumer thật dùng `profile.events.v1`,
refetch public snapshot rồi thay toàn bộ fragment Profile dưới lock Search.
Không trộn draft PROFILE events; Tutor full rebuild bị từ chối trong chế độ này vì
Profile hiện chưa cung cấp revision/export. Bộ test xác minh shape public/hidden,
không xác minh credential issuance hoặc producer delivery thật.

## Skill notification mode (branch-backed, opt-in)

See [audited owner contracts](integration-contracts.md#skill-opt-in-notification-compatibility-implemented).
Enable `SEARCH_LEGACY_SKILL_ENABLED` only with `SEARCH_ENABLED`, `KAFKA_ENABLED`,
`SEARCH_SKILL_URL` and `SEARCH_SKILL_TOKEN` deliberately configured. Credential
issuance/renewal remains an owner integration prerequisite. The reader uses
`skill.events`; failures go to `search.skill.events.DLT`, which Search declares at
startup. Replay after repairing failures. Runtime defaults remain disabled.

This mode serializes fetch-and-replace with Tutor writes, blocks versioned SKILLS
snapshots and rejects Tutor rebuild. It does not bootstrap all preexisting Tutors.
Catalog events without tutorUserId are ignored; no all-Tutor reindex on taxonomy
changes is implied. Never switch draft/notification modes on an existing index
without an agreed reinitialization/replay plan. The independently declared Skill IDs
are not attributed to teaching pairs. Search query requests still read only ES.

### Review and Marketplace owner events

See [audited owner contracts](integration-contracts.md#branch-follow-up--2026-12-02).
`SEARCH_LEGACY_REPUTATION_ENABLED` reads `review.events.v1`;
`SEARCH_LEGACY_OPPORTUNITY_ENABLED` reads `marketplace.events.v1`. Both require
`SEARCH_ENABLED` and `KAFKA_ENABLED`, need no owner credential, and default to
false. Failures go to `search.review.events.v1.DLT` and
`search.marketplace.events.v1.DLT`, declared by Search at startup. Events carry no
source revision, so Search stores the envelope `occurredAt` (microseconds) as the
fragment revision and ignores an event older than the stored one: replaying the DLT
cannot restore an older summary or reopen a closed Opportunity.
Each mode blocks the matching versioned snapshots and full rebuild of its index. A
rebuild queued or running before a mode was enabled is failed
(`<SOURCE>_EXPORT_VERSION_REQUIRED` or `OWNER_NATIVE_SOURCE_ENABLED`) instead of
swapping in an index that lacks owner-event writes.
