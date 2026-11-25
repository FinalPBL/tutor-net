# Search Postman artifacts

Tất cả artifact tại đây thuộc Search. Các API nguồn là **draft do người dùng chấp
thuận để mô phỏng**, chưa được owner công bố. Không dùng cấu hình Postman Identity
ở root và không publish/rebind workspace trong quá trình này.

- `collections/search-service/`: 8 request đọc/validation/auth, có assertion.
- `collections/search-operations/`: lệnh POST tạo rebuild, chạy riêng có chủ đích.
- `environments/local-example.environment.yaml`: URL mẫu và ô trống cho token.
- `mocks/`: Profile, Skills, Availability, Reputation, Opportunity.
- `simulations/search-sources.sim.yaml`: 5 owner trên một cổng theo route key.

## Kiểm tra contract và chạy requests

```bash
postman collection lint postman/collections
postman environment lint postman/environments/local-example.environment.yaml
postman collection run postman/collections/search-service -e .local/search.environment.yaml --no-report-events
```

Tạo environment local từ ví dụ, bật và điền learnerToken/tutorToken/operatorToken
bằng cơ chế secret của môi trường. `.local/` bị gitignore. Không commit token hoặc
xuất request header chứa credential vào report. Search phải chạy với cùng issuer,
audience và operator allowlist. Collection đọc không tạo job. Request tạo rebuild
nằm trong collection vận hành riêng.

Integration test `SearchServiceIT.savedPostmanRequestsExerciseTheRealApplication`
chạy collection trên HTTP server Search thật, PostgreSQL/Elasticsearch/Kafka thật;
JWT có khóa test tạm, environment được xóa sau chạy. Assertions là bằng chứng cho
Search trong môi trường này; không xác minh producer thật.

## Chạy dependency simulation

```bash
postman simulation run postman/simulations/search-sources.sim.yaml --port 49185 --output ndjson
```

Owner base URL: `http://127.0.0.1:49185/profile`, `/skills`, `/availability`,
`/reputation`, `/opportunity`. Test tự khởi động simulation trên cổng trống và dừng
sau chạy. Có thể cấp `SEARCH_SIMULATION_URL` cho test khi đã chạy simulation riêng;
không chạy nhiều suite dùng chung fixture state cùng lúc.

Mỗi owner hỗ trợ test-only control:

- `POST /__test/reset` với `{items, pageSize?, delayMs?, errorStatus?, html?, cursorLoop?, profile?}`.
- `GET /__test/stats` trả số request nghiệp vụ, không đếm request control.
- `GET /internal/v1/search-export?source=PROFILE` (source tương ứng từng owner).
- Profile còn có `GET /internal/v1/profiles/{id}` theo shape contract đã khảo sát.

Đọc [integration-contracts](../docs/search/integration-contracts.md) và
[simulation context](simulations/search-sources.context.md) trước khi đổi fixture.
Các endpoint control chỉ tồn tại ở mock. Search production không có các endpoint này.
