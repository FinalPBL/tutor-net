ALTER TABLE marketplace_quota_compensations
    ADD COLUMN remote_consumed_at TIMESTAMPTZ,
    ADD COLUMN committed_at TIMESTAMPTZ;
