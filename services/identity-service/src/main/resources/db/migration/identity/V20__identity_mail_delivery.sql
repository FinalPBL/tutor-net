-- Identity-only SMTP delivery spool. Payload is AES-GCM encrypted with an external key.
CREATE TABLE identity_mail_deliveries (
    id UUID PRIMARY KEY,
    payload BYTEA NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    available_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    claim_id UUID,
    lease_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_identity_mail_available ON identity_mail_deliveries(available_at);
CREATE INDEX idx_identity_mail_expiry ON identity_mail_deliveries(expires_at);
