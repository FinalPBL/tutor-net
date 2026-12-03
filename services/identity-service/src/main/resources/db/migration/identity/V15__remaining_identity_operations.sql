CREATE UNIQUE INDEX uq_accounts_user_provider ON accounts(user_id,provider);
CREATE UNIQUE INDEX uq_identifier_account_type ON account_identifiers(account_id,identifier_type);

CREATE TABLE identity_email_changes (
    user_id UUID PRIMARY KEY REFERENCES users(id),
    email VARCHAR(320) NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE,
    auth_version INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO permissions(id,code,resource,action,description,created_at) VALUES
('20000000-0000-0000-0000-000000000001','identity.users.read','identity.users','read','Read Identity accounts',CURRENT_TIMESTAMP),
('20000000-0000-0000-0000-000000000002','identity.users.status','identity.users','status','Lock, unlock, disable and enable accounts',CURRENT_TIMESTAMP),
('20000000-0000-0000-0000-000000000003','identity.sessions.read','identity.sessions','read','Read account sessions',CURRENT_TIMESTAMP),
('20000000-0000-0000-0000-000000000004','identity.sessions.revoke','identity.sessions','revoke','Revoke account sessions',CURRENT_TIMESTAMP);
INSERT INTO role_permissions(role_id,permission_id)
SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='ADMIN';
