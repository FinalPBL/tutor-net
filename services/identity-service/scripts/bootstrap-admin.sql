-- Run explicitly once with psql -v user_id=<verified-user-uuid> -f scripts/bootstrap-admin.sql.
-- Uses Identity's own database. No password is accepted or generated here.
\set ON_ERROR_STOP on
BEGIN;
SELECT id FROM identity_admin_guard WHERE id=1 FOR UPDATE;
SELECT set_config('identity.bootstrap_user', :'user_id', true);
DO $$
DECLARE target UUID := current_setting('identity.bootstrap_user')::UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN') THEN
        RAISE EXCEPTION 'Bootstrap refused: an ADMIN assignment already exists';
    END IF;
    PERFORM id FROM users WHERE id=target FOR UPDATE;
    IF NOT EXISTS (
        SELECT 1 FROM users u JOIN accounts a ON a.user_id=u.id
        JOIN account_identifiers i ON i.account_id=a.id
        WHERE u.id=target AND u.status='ACTIVE' AND a.provider='LOCAL'
        AND i.identifier_type='EMAIL' AND i.verified_at IS NOT NULL
    ) THEN RAISE EXCEPTION 'Bootstrap requires an existing active, verified LOCAL user'; END IF;
    INSERT INTO user_roles(user_id,role_id,assigned_at)
        SELECT target,id,CURRENT_TIMESTAMP FROM roles WHERE code='ADMIN';
    UPDATE users SET auth_version=auth_version+1,row_version=row_version+1,updated_at=CURRENT_TIMESTAMP WHERE id=target;
    UPDATE identity_refresh_tokens SET revoked=TRUE WHERE user_id=target;
    INSERT INTO identity_security_audit(id,actor_user_id,target_user_id,action,reason,occurred_at)
        VALUES(gen_random_uuid(),target,target,'ADMIN_BOOTSTRAPPED','Explicit database-owner bootstrap',CURRENT_TIMESTAMP);
END $$;
COMMIT;
