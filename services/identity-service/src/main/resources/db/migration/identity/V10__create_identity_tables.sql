CREATE TABLE users (
    id UUID PRIMARY KEY,
    status VARCHAR(32) NOT NULL,
    auth_version INTEGER NOT NULL DEFAULT 1,
    row_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED', 'LOCKED'))
);

CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    provider VARCHAR(32) NOT NULL,
    provider_subject VARCHAR(255),
    row_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_accounts_provider CHECK (provider IN ('LOCAL', 'GOOGLE', 'APPLE', 'FACEBOOK')),
    -- PostgreSQL UNIQUE treats NULL values as distinct, allowing multiple LOCAL accounts.
    CONSTRAINT uq_accounts_provider_subject UNIQUE (provider, provider_subject)
);

CREATE INDEX idx_accounts_user_id ON accounts (user_id);

CREATE TABLE account_identifiers (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL,
    identifier_type VARCHAR(32) NOT NULL,
    identifier_value VARCHAR(320) NOT NULL,
    identifier_normalized VARCHAR(320) NOT NULL,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_account_identifiers_account FOREIGN KEY (account_id)
        REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT ck_account_identifiers_type CHECK (identifier_type IN ('EMAIL', 'PHONE', 'USERNAME')),
    CONSTRAINT uq_account_identifiers_type_normalized UNIQUE (identifier_type, identifier_normalized)
);

CREATE INDEX idx_account_identifiers_account_id ON account_identifiers (account_id);

CREATE TABLE password_credentials (
    account_id UUID PRIMARY KEY,
    password_hash VARCHAR(255) NOT NULL,
    password_algorithm VARCHAR(32) NOT NULL,
    password_changed_at TIMESTAMPTZ NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_password_credentials_account FOREIGN KEY (account_id)
        REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT ck_password_credentials_algorithm CHECK (password_algorithm IN ('BCRYPT'))
);
