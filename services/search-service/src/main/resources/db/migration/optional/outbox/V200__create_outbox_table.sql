CREATE TABLE IF NOT EXISTS platform_outbox_event (
    id UUID PRIMARY KEY,
    topic VARCHAR(255) NOT NULL,
    message_key VARCHAR(255),
    event_type VARCHAR(255) NOT NULL,
    event_version INTEGER NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    claimed_at TIMESTAMPTZ,
    next_attempt_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 5,
    last_error TEXT,
    claim_token UUID,
    lease_until TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_platform_outbox_claim
    ON platform_outbox_event (status, next_attempt_at, created_at);
CREATE INDEX IF NOT EXISTS idx_platform_outbox_processing
    ON platform_outbox_event (status, claimed_at);
CREATE INDEX IF NOT EXISTS idx_platform_outbox_lease
    ON platform_outbox_event (status, lease_until);
