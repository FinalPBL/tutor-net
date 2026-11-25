-- Token versions are compared with users.auth_version, which V16 widened to BIGINT.
ALTER TABLE identity_refresh_tokens ALTER COLUMN auth_version TYPE BIGINT;
ALTER TABLE identity_action_tokens ALTER COLUMN auth_version TYPE BIGINT;
ALTER TABLE identity_email_changes ALTER COLUMN auth_version TYPE BIGINT;

-- refresh_tokens.expires_at index is part of the business ERD; action tokens expire the same way.
CREATE INDEX idx_identity_refresh_expires ON identity_refresh_tokens(expires_at);
CREATE INDEX idx_identity_action_expires ON identity_action_tokens(expires_at);
