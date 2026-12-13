CREATE TABLE notification_push_deliveries (
    notification_id UUID PRIMARY KEY REFERENCES notifications(id) ON DELETE CASCADE,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'RETRY', 'ACCEPTED', 'NO_DEVICES', 'DEAD')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    next_attempt_at TIMESTAMPTZ,
    claim_token UUID,
    lease_until TIMESTAMPTZ,
    last_error_code VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ,
    CHECK (status <> 'PROCESSING' OR (claim_token IS NOT NULL AND lease_until IS NOT NULL))
);

CREATE INDEX idx_notification_push_due
    ON notification_push_deliveries (next_attempt_at, created_at)
    WHERE status IN ('PENDING', 'RETRY');
CREATE INDEX idx_notification_push_expired_claim
    ON notification_push_deliveries (lease_until)
    WHERE status = 'PROCESSING';
