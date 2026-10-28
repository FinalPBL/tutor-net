-- Review reference only: not a runtime migration and not safe to apply over existing tables.
-- Source: user-supplied ERD, 2026-10-26. Exactly ten tables.
-- Image clips three lengths: identifier_value/identifier_normalized=320 and
-- provider_subject=255 are provisional, retained from current source.
-- Timestamp precision, defaults, CHECK and ON DELETE policies are not specified by image.
-- This reference uses unqualified TIMESTAMPTZ, no inferred defaults/CHECKs,
-- and PostgreSQL's default NO ACTION for foreign keys.
CREATE TABLE users (
    id UUID PRIMARY KEY,
    status VARCHAR(32) NOT NULL,
    auth_version BIGINT NOT NULL,
    row_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX users_status_index ON users(status);

CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    provider VARCHAR(32) NOT NULL,
    provider_subject VARCHAR(255),
    last_login_at TIMESTAMPTZ,
    row_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE(provider, provider_subject)
);
CREATE INDEX accounts_user_id_index ON accounts(user_id);

CREATE TABLE account_identifiers (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    identifier_type VARCHAR(16) NOT NULL,
    identifier_value VARCHAR(320) NOT NULL,
    identifier_normalized VARCHAR(320) NOT NULL,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE(account_id, identifier_type),
    UNIQUE(identifier_type, identifier_normalized)
);
CREATE INDEX account_identifiers_account_id_index ON account_identifiers(account_id);

CREATE TABLE password_credentials (
    account_id UUID PRIMARY KEY REFERENCES accounts(id),
    password_hash VARCHAR(512) NOT NULL,
    password_algorithm VARCHAR(64) NOT NULL,
    password_changed_at TIMESTAMPTZ NOT NULL,
    row_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    token_hash VARCHAR(512) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX refresh_tokens_user_id_index ON refresh_tokens(user_id);
CREATE INDEX refresh_tokens_user_id_revoked_at_index ON refresh_tokens(user_id, revoked_at);
CREATE INDEX refresh_tokens_expires_at_index ON refresh_tokens(expires_at);

CREATE TABLE roles (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(128) NOT NULL,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE permissions (
    id UUID PRIMARY KEY,
    code VARCHAR(128) NOT NULL UNIQUE,
    resource VARCHAR(64) NOT NULL,
    action VARCHAR(64) NOT NULL,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE(resource, action)
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id),
    role_id UUID NOT NULL REFERENCES roles(id),
    granted_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(user_id, role_id)
);
CREATE INDEX user_roles_role_id_index ON user_roles(role_id);

CREATE TABLE role_permissions (
    role_id UUID NOT NULL REFERENCES roles(id),
    permission_id UUID NOT NULL REFERENCES permissions(id),
    granted_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(role_id, permission_id)
);
CREATE INDEX role_permissions_permission_id_index ON role_permissions(permission_id);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(150) NOT NULL,
    event_version INTEGER NOT NULL,
    payload JSONB NOT NULL,
    correlation_id UUID,
    causation_id UUID,
    occurred_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX outbox_events_occurred_at_index ON outbox_events(occurred_at);
