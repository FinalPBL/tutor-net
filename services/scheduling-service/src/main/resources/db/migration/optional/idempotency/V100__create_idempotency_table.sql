CREATE TABLE IF NOT EXISTS platform_idempotency_record (
    id UUID PRIMARY KEY,
    operation_scope VARCHAR(160) NOT NULL,
    caller_scope VARCHAR(160) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint VARCHAR(128) NOT NULL,
    state VARCHAR(24) NOT NULL,
    response_status INTEGER,
    response_content_type VARCHAR(255),
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_platform_idempotency_scope_key
        UNIQUE (operation_scope, caller_scope, idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_platform_idempotency_expiry
    ON platform_idempotency_record (expires_at);
