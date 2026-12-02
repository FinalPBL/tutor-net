# Search verification — 28/10/2026

## Kết quả hiện hành

**PASS cho phạm vi Search với nguồn mô phỏng được người dùng duyệt.** Chỉ sửa trong
`services/search-service/`; không commit, push, deploy hoặc sửa Identity. Các contract
nguồn còn là draft. Kết quả này chưa phải nghiệm thu E2E hệ thống thật.

| Kiểm tra | Kết quả |
|---|---|
| `bash ./mvnw -U -B -ntp clean verify` | **BUILD SUCCESS**, 01:09, kết thúc 00:32:47 +07:00 |
| Unit/ArchUnit (Surefire) | 150 tests, 0 failure, 0 error, 0 skip |
| Integration (Failsafe) | 30 tests, 0 failure, 0 error, 0 skip; trong đó 19 SearchServiceIT |
| Tổng | 180 tests đạt |
| JaCoCo instruction coverage | **87.63%**, 9347 covered / 1319 missed; giữ ngưỡng 60% |
| Spotless, architecture gate | PASS |
| SBOM | CycloneDX 1.6 tạo thành công, 203 components |
| Postman trên Search thật | 8 requests, 17 assertions, 0 failed, CLI exit 0 |
| `postman collection lint postman/collections` | 9 request files, 0 error / 0 warning |
| `postman environment lint postman/environments/local-example.environment.yaml` | 0 error / 0 warning |
| `postman spec lint docs/search/openapi.yaml --issueType=syntax` | OpenAPI 3.1, no issues |
| Actual HTTP → OpenAPI response schema | TutorPage, OpportunityPage, Problem đều PASS (Python jsonschema Draft202012) |
| Bảo toàn source ngoài Search | 834 file có checksum trước/sau, **0 thay đổi** |

Postman governance lint cần đăng nhập nên không chạy; đã dùng syntax lint local theo
hướng dẫn CLI. Không đăng nhập/publish/rebind workspace Identity để làm việc này.
CycloneDX in warning về keyword schema `meta:enum`/`deprecated`; gate và việc tạo BOM
vẫn thành công. Lỗi structured logging trùng requestId gặp ở baseline đã sửa trong
bản Search; log gate cuối không còn lỗi appender trùng trường.

## Môi trường và baseline

- Ubuntu, Docker 29.1.3; JDK 25.0.4.1 biên dịch target Java 21.
- Spring Boot 4.1.1; Maven Wrapper của service; Postman CLI 1.76.0.
- Stores thật bằng Testcontainers: `postgres:18-alpine`,
  `docker.elastic.co/elasticsearch/elasticsearch:9.1.5`, `apache/kafka:4.1.0`.
  ES heap 512 MB, một primary và không replica trong test.
- Search chạy HTTP thật trên cổng ngẫu nhiên. JWKS/RSA signer tạm do Search test tạo;
  không gọi Identity. Token environment của Postman bị xóa sau test; không lưu vào repo.
- 5 API owner dùng Postman simulation trên cổng ngẫu nhiên, tự khởi động/dừng trong
  integration test. ES/Kafka/PostgreSQL không được mock Java để thay thế integration.
- Template source: working tree tại HEAD `870c85c020bbd5cc2fe08b3860da2195aa330c3e`,
  gồm các thay đổi đã có trước. Instantiate bằng script sau dry-run, PLAN đã được
  sao lưu và đối chiếu checksum. Baseline trước business code: 138 unit/architecture
  + 11 integration, tất cả đạt. Xem fingerprint trong [design-decisions](design-decisions.md).

## Hành vi đã kiểm chứng

| Nhóm | Bằng chứng đã chạy |
|---|---|
| Tutor query | Đủ 7 filter, tổ hợp AND, repeated ID OR; Subject/Grade cùng capability, giá cùng rate, lịch cùng window; timezone Instant; unrated; empty; validation; bounded page/sort |
| Public card | Whitelist không lộ revision/visible/email/password; profile ẩn gỡ nội dung; event owner khác không resurrect |
| Auth | Anonymous, token malformed, sai audience, expired → 401; sai role/operator client/scope → 403; operator đúng tạo/list/get job |
| Kafka | 5 draft topic qua broker thật; duplicate/reordered revision và tombstone; poison JSON vào DLT, record hợp lệ sau vẫn đi tiếp; unit test chặn version/type/producer/key/date sai |
| Opportunity | OPEN và expiry bắt buộc; filter; closed/deleted/expired bị loại; OPEN revision cũ không hồi sinh listing |
| Rebuild | Đọc mọi owner, nhiều page; dựng target từ source; live revision mới thắng snapshot cũ; refresh và alias swap; counters/timestamps/state |
| Race/recovery | 8 enqueue đồng thời chỉ một thành công; hai worker chỉ một claim; metadata RUNNING/SWITCHING và alias đã/ chưa swap được reconcile; failed live target không cutover |
| Restore | Xóa serving index thật, giữ generation lịch sử có document khác; bootstrap mới rỗng và rebuild chỉ từ owner export, không dùng lại lịch sử |
| Source fault | 503, 502 HTML, timeout, cursor lặp → job FAILED và giữ alias hiện hành; lỗi không lộ upstream URL/token/body |
| ES dependency | Đóng serving index thật → API 503 ProblemDetail, không giả trả danh sách rỗng thành công; mở lại phục hồi query |
| No fan-out | Query khi mọi owner trả 503 vẫn thành công với dữ liệu ES; counter request source không tăng |
| Profile compatibility | HTTP public snapshot đúng shape đã khảo sát; BOTH/rates; hidden bỏ dữ liệu; ID mismatch bị chặn; notification contract unit test |
| Schema/architecture | Đúng 12 cột ERD, 3 index ERD + PK/unique active; không tạo optional tables hoặc bảng owner; các rule Clean Architecture đạt |
| Logging | MDC/event context/metadata có tên trùng vẫn không tạo key JSON trùng; request completion log được ghi trong runtime test |

Trace request nghiệp vụ tới mock từ lần chạy cuối: `{"profile": 6, "skills": 2, "availability": 2, "reputation": 2, "opportunity": 7}`.
HTTP status của các request nguồn đã quan sát: `{"200": 17, "502": 1, "503": 1}`.
Đây là traffic Search gọi simulation, không phải producer thật. Mock không xác minh
quyền service JWT và không cung cấp snapshot store production.

## Smoke tải đồng thời

Dataset: một Tutor có 2 capability, 2 rate, 2 window và reputation; một Opportunity
OPEN. 50 request HTTP đồng thời lọc cùng Subject; các source đều cấu hình lỗi 503.

```text
requests=50 errors=0 p50_ms=60 p95_ms=81 max_ms=86
```

Tất cả đáp ứng đúng dữ liệu, không tăng source request counter. Đây là smoke của
50 request trên fixture nhỏ, không tương đương 50 user session với nhiều nghiệp vụ.
Chưa đo throughput, CPU/RAM, projection lag hoặc dataset/filter mix đại diện.
Không đặt các số đo local thành SLA p95/p99.

## Mức kiểm chứng của ma trận PLAN

- T01–T04, T06, T08, T12, T14, T18: đã có test ở phạm vi local/draft tương ứng.
- T05: page/sort/tie-breaker theo ID và live offset contract; chưa stress thay đổi
  giữa trang trên dataset lớn.
- T07: tombstone/visibility mô phỏng đạt; delivery account locked/mất role thật chưa chạy.
- T09–T11: duplicate/reorder/DLT poison đạt; chưa kill broker giữa write/offset commit,
  chưa inject lỗi publish DLT, crash process thật hoặc đảo response legacy đồng thời.
- T13: ES index unavailable đạt; chưa tạo partial-shard timeout bằng fault injection.
- T15–T17: snapshot/live overlap, alias reconciliation và restore từ source đạt;
  chưa kill process/DB ở từng ranh giới commit hoặc thử retention/watermark owner thật.
- T19: smoke 50 request đạt, benchmark đại diện còn NOT_RUN.
- T20: E2E owner thật **NOT_RUN**, còn GAP-01…08.

Không dùng Elasticsearch bulk API; implementation ghi điều kiện từng document nên
không có bulk partial-response để kiểm thử. Backfill/live failure làm job dừng;
runbook ghi rõ ý nghĩa counter và điều kiện retry.

## Evidence và chạy lại

Lệnh chạy tại thư mục service:

```bash
bash ./mvnw -U -B -ntp clean verify
postman collection lint postman/collections
postman environment lint postman/environments/local-example.environment.yaml
postman spec lint docs/search/openapi.yaml --issueType=syntax
```

Artifact sinh lại trong `target/` (gitignored):

- `surefire-reports/`, `failsafe-reports/`: XML từng test suite và summary.
- `site/jacoco/`: HTML/XML coverage; `classes/META-INF/sbom/application.cdx.json`: SBOM.
- `postman/run.log`: request/assertion summary trên API Search thật.
- `postman/http-samples.json`: response thật dùng đối chiếu schema.
- `test-logs/search-simulation.ndjson`: owner calls và failure injection.
- `search-load-result.txt`: số đo smoke đồng thời.

Toàn bộ Maven stdout của gate bàn giao tại `/tmp/search-delivery-verify.log` trong
session này; file tạm không phải artifact version control. Root contracts, Gateway,
Identity/Profile, template và hạ tầng không bị sửa. Chưa chạy deploy hoặc E2E owner thật.

## Search image security maintenance — 2026-11-06

CI run `42230084161` passed the application gate and container smoke but rejected
the image for fixable HIGH/CRITICAL vulnerabilities. Search now overrides the Boot
4.1.1 BOM with Tomcat 11.0.25, Jackson 2.21.7/3.1.7, Snappy 1.1.10.9 and LZ4
1.11.4. Remove these overrides when the parent BOM supplies equivalent or newer
patches. The Dockerfile pins a refreshed Distroless digest for the libbrotli fix;
security scan thresholds and ignore rules are unchanged.

After the dependency update, `bash scripts/ci/verify.sh` passed 150 unit/architecture
and 30 integration tests with zero skips and 87.63% instruction coverage. The
packaged-image smoke also passed with non-root execution, a read-only filesystem
and real PostgreSQL. Owner HTTP integration remains tested against the existing
draft Postman stand-ins, not deployed owner services.

Trivy 0.70.0 scanning the exported runtime image with `--scanners vuln
--severity HIGH,CRITICAL --ignore-unfixed --exit-code 1` passed: zero findings
at that gate threshold for both Debian packages and the application JAR.

## Owner branch follow-up — 2026-11-25

Audited fetched `origin/feat/profile-service`, `origin/feat/skill-service` and
`origin/feat/marketplace-service`; exact commits and unresolved contracts are recorded
in [integration-contracts](integration-contracts.md#branch-audit--2026-11-25).
Classification EXTEND; only Search code/docs/tests changed, no commit/push/deploy.

`bash ./mvnw -U -B -ntp clean verify`: **BUILD SUCCESS**, 01:16.
154 unit/architecture + 34 integration = **188 tests**, zero failures/errors/skips.
SearchServiceIT now contains 23 cases. JaCoCo instructions: 9758 covered / 1306 missed
(88.20%); unchanged threshold passes. Spotless and SBOM pass. Existing Postman smoke
still passes 8 requests / 17 assertions. No fresh vulnerability-scan claim is made.

New evidence covers branch-shaped Skill GET capability with bearer header, exact
subject/grade pairs, removal, invalid ID/missing lists, 401/404/502/503 and timeout
preserving indexed data. Real Kafka invalidations trigger Search to fetch current
HTTP snapshots; replay clears old data and cannot restore a hidden Tutor. Unit tests
cover malformed envelopes, shared-topic catalog events, disabled defaults, rejecting
mixed draft writes and rejecting Tutor rebuild without a versioned Skill export.
Search accepts signed `at+jwt` with correct audience/role and rejects expired,
wrong-audience, wrong-role and wrong-type variants. Existing Profile tests still pass.

Simulation trace confirms 10 Skill capability responses with 200, and one each of
401/404/502/503. A timed-out caller can coexist with the mock's eventual 200 response;
the test asserts that Search did not overwrite prior data. Trace is regenerated at
`target/test-logs/search-simulation.ndjson`; context is versioned alongside the sim.
Gate stdout for this session: `/tmp/search-owner-integration-verify.log` (temporary).

These are branch-source checks plus caller integration against locally maintained
stand-ins. Reused the existing mocks, with no external Postman mock discovery,
publishing or deployment. Real owner processes/credentials, lifecycle completeness,
initial backfill, taxonomy invalidation and representative load remain unverified.
Marketplace integration is blocked by the documented owner contract gap, not counted
as passing because the old draft simulation passes.
