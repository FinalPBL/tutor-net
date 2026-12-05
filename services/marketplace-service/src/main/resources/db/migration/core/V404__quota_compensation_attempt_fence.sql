ALTER TABLE marketplace_quota_compensations
    ADD COLUMN attempt_token UUID,
    ADD COLUMN lease_until TIMESTAMPTZ;
