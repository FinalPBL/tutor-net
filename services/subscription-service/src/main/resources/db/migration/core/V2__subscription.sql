CREATE TABLE subscription_accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE,
    plan VARCHAR(16) NOT NULL CHECK (plan IN ('FREE', 'PLUS', 'PRO')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED')),
    quota_limit INTEGER NOT NULL CHECK (quota_limit >= 0),
    quota_consumed INTEGER NOT NULL DEFAULT 0 CHECK (quota_consumed >= 0 AND quota_consumed <= quota_limit),
    started_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE subscription_quota_consumptions (
    id UUID PRIMARY KEY,
    subscription_id UUID NOT NULL REFERENCES subscription_accounts(id),
    request_id UUID NOT NULL,
    consumed_at TIMESTAMPTZ NOT NULL,
    UNIQUE (subscription_id, request_id)
);

CREATE INDEX idx_subscription_quota_consumptions_subscription
    ON subscription_quota_consumptions (subscription_id, consumed_at);
