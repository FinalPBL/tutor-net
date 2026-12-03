CREATE TABLE moderation_audit (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_user_id UUID NOT NULL,
    target_type VARCHAR(16) NOT NULL CHECK (target_type IN ('POST', 'COMMENT')),
    target_id UUID NOT NULL,
    action VARCHAR(16) NOT NULL CHECK (action IN ('HIDE', 'RESTORE')),
    occurred_at TIMESTAMPTZ NOT NULL
);
-- Logical references retain the audit when content is physically deleted.
CREATE INDEX moderation_audit_target_index ON moderation_audit(target_type, target_id, occurred_at);
