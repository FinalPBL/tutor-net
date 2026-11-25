-- Preserve V10-V15 checksums. Narrowing VARCHAR fails rather than truncating data.
ALTER TABLE users ALTER COLUMN auth_version TYPE BIGINT;
CREATE INDEX idx_users_status ON users(status);
ALTER TABLE accounts ADD COLUMN last_login_at TIMESTAMPTZ;
DROP INDEX uq_accounts_user_provider;
ALTER TABLE account_identifiers ALTER COLUMN identifier_type TYPE VARCHAR(16);
ALTER TABLE account_identifiers ADD COLUMN updated_at TIMESTAMPTZ;
UPDATE account_identifiers SET updated_at = COALESCE(verified_at, created_at);
ALTER TABLE account_identifiers ALTER COLUMN updated_at SET NOT NULL;
ALTER TABLE password_credentials ALTER COLUMN password_hash TYPE VARCHAR(512);
ALTER TABLE password_credentials ALTER COLUMN password_algorithm TYPE VARCHAR(64);
ALTER TABLE roles ALTER COLUMN name TYPE VARCHAR(128);
ALTER TABLE permissions ALTER COLUMN code TYPE VARCHAR(128);
ALTER TABLE permissions ALTER COLUMN resource TYPE VARCHAR(64);
ALTER TABLE permissions ALTER COLUMN action TYPE VARCHAR(64);
ALTER TABLE permissions ADD COLUMN updated_at TIMESTAMPTZ;
UPDATE permissions SET updated_at = created_at;
ALTER TABLE permissions ALTER COLUMN updated_at SET NOT NULL;
ALTER TABLE user_roles RENAME COLUMN assigned_at TO granted_at;
ALTER TABLE role_permissions ADD COLUMN granted_at TIMESTAMPTZ;
-- Historical grant timestamps were not stored; migration time is the fallback.
UPDATE role_permissions SET granted_at = CURRENT_TIMESTAMP;
ALTER TABLE role_permissions ALTER COLUMN granted_at SET NOT NULL;
-- Replaced by a transaction-scoped advisory lock in all administration writers.
DROP TABLE identity_admin_guard;
