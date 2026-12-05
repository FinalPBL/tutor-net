-- Historical rows may share a Subscription request key. Enforce uniqueness as rows are fenced.
CREATE UNIQUE INDEX uq_marketplace_quota_compensation_fenced_request
    ON marketplace_quota_compensations (user_id, request_id)
    WHERE attempt_token IS NOT NULL;
