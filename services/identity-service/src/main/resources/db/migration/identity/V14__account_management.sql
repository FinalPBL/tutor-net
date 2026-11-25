CREATE TABLE identity_admin_guard (id INTEGER PRIMARY KEY CHECK (id=1));
INSERT INTO identity_admin_guard(id) VALUES (1);
CREATE TABLE identity_security_audit (
    id UUID PRIMARY KEY,
    actor_user_id UUID NOT NULL REFERENCES users(id),
    target_user_id UUID NOT NULL REFERENCES users(id),
    action VARCHAR(80) NOT NULL,
    reason VARCHAR(500),
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_identity_security_audit_target ON identity_security_audit(target_user_id,occurred_at);
