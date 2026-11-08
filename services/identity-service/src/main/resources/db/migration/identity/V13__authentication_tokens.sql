CREATE TABLE identity_refresh_tokens (
 token_hash CHAR(64) PRIMARY KEY,
 user_id UUID NOT NULL REFERENCES users(id),
 family_id UUID NOT NULL,
 auth_version INTEGER NOT NULL,
 expires_at TIMESTAMPTZ NOT NULL,
 created_at TIMESTAMPTZ NOT NULL,
 consumed BOOLEAN NOT NULL DEFAULT FALSE,
 revoked BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_identity_refresh_family ON identity_refresh_tokens(family_id);
CREATE INDEX idx_identity_refresh_user ON identity_refresh_tokens(user_id);
CREATE TABLE identity_action_tokens (
 token_hash CHAR(64) PRIMARY KEY,
 user_id UUID NOT NULL REFERENCES users(id),
 purpose VARCHAR(32) NOT NULL CHECK (purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')),
 auth_version INTEGER NOT NULL,
 expires_at TIMESTAMPTZ NOT NULL,
 created_at TIMESTAMPTZ NOT NULL,
 consumed BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_identity_action_user_purpose ON identity_action_tokens(user_id,purpose,created_at);
