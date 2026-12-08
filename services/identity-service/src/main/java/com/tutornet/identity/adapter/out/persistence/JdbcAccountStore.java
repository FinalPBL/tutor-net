package com.tutornet.identity.adapter.out.persistence;

import com.tutornet.identity.application.port.in.AccountOperations.*;
import com.tutornet.identity.application.port.out.AccountStore;
import com.tutornet.identity.platform.id.IdGenerator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

public final class JdbcAccountStore implements AccountStore {
    private final JdbcTemplate jdbc;
    private final IdGenerator ids;

    public JdbcAccountStore(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public void lockAdministration() {
        jdbc.execute("SELECT pg_advisory_xact_lock(73194001)");
    }

    private static final String USER_FROM = """
        FROM users u JOIN LATERAL (
            SELECT i.identifier_normalized,i.verified_at FROM accounts a
            JOIN account_identifiers i ON i.account_id=a.id AND i.identifier_type='EMAIL'
            WHERE a.user_id=u.id ORDER BY CASE WHEN a.provider='LOCAL' THEN 0 ELSE 1 END,a.id LIMIT 1
        ) i ON TRUE
        """;
    private static final String USER_SELECT = """
        SELECT u.id,u.status,u.row_version,i.identifier_normalized,i.verified_at,
          ARRAY(SELECT r.code FROM roles r JOIN user_roles ur ON ur.role_id=r.id
                WHERE ur.user_id=u.id ORDER BY r.code) AS role_codes
        """;

    private UserDetails details(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        var roles = rs.getArray("role_codes");
        try {
            return new UserDetails(
                    rs.getObject("id", UUID.class),
                    rs.getString("identifier_normalized"),
                    rs.getString("status"),
                    rs.getTimestamp("verified_at") != null,
                    List.of((String[]) roles.getArray()),
                    rs.getLong("row_version"));
        } finally {
            roles.free();
        }
    }

    public Optional<UserDetails> user(UUID id) {
        return jdbc.query(USER_SELECT + USER_FROM + " WHERE u.id=?", this::details, id).stream()
                .findFirst();
    }

    public UserPage users(String email, int page, int size) {
        String from = USER_FROM + (email == null ? "" : " WHERE i.identifier_normalized=?");
        Object[] countArgs = email == null ? new Object[] {} : new Object[] {email};
        long total = Objects.requireNonNull(jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, countArgs));
        Object[] args = email == null
                ? new Object[] {size, (long) page * size}
                : new Object[] {email, size, (long) page * size};
        List<UserDetails> found =
                jdbc.query(USER_SELECT + from + " ORDER BY u.created_at,u.id LIMIT ? OFFSET ?", this::details, args);
        return new UserPage(found, page, size, total);
    }

    public List<SessionView> sessions(UUID user, UUID current, Instant now, int page, int size) {
        return jdbc.query(
                """
            SELECT family_id,MIN(created_at) created_at,MAX(created_at) last_used_at,MAX(expires_at) expires_at
            FROM identity_refresh_tokens WHERE user_id=? GROUP BY family_id
            HAVING BOOL_OR(NOT consumed AND NOT revoked AND expires_at>?)
            ORDER BY MIN(created_at),family_id LIMIT ? OFFSET ?
            """,
                (rs, n) -> new SessionView(
                        rs.getObject("family_id", UUID.class),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("last_used_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        current.equals(rs.getObject("family_id", UUID.class))),
                user,
                Timestamp.from(now),
                size,
                (long) page * size);
    }

    public Optional<SessionView> session(UUID user, UUID session, UUID current, Instant now) {
        return jdbc
                .query(
                        """
            SELECT family_id,MIN(created_at) created_at,MAX(created_at) last_used_at,MAX(expires_at) expires_at
            FROM identity_refresh_tokens WHERE user_id=? AND family_id=? GROUP BY family_id
            HAVING BOOL_OR(NOT consumed AND NOT revoked AND expires_at>?)
            """,
                        (rs, n) -> new SessionView(
                                rs.getObject("family_id", UUID.class),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("last_used_at").toInstant(),
                                rs.getTimestamp("expires_at").toInstant(),
                                current.equals(rs.getObject("family_id", UUID.class))),
                        user,
                        session,
                        Timestamp.from(now))
                .stream()
                .findFirst();
    }

    public boolean ownsSession(UUID user, UUID session) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM identity_refresh_tokens WHERE user_id=? AND family_id=?)",
                Boolean.class,
                user,
                session));
    }

    public void revokeAll(UUID user) {
        jdbc.update("UPDATE identity_refresh_tokens SET revoked=TRUE WHERE user_id=?", user);
    }

    public void revokeOthers(UUID user, UUID current) {
        jdbc.update("UPDATE identity_refresh_tokens SET revoked=TRUE WHERE user_id=? AND family_id<>?", user, current);
    }

    public boolean hasPermission(UUID user, String permission) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id=ur.role_id JOIN permissions p ON p.id=rp.permission_id WHERE ur.user_id=? AND p.code=?)",
                Boolean.class,
                user,
                permission));
    }

    public List<PermissionView> permissions() {
        return jdbc.query(
                "SELECT code,resource,action,description FROM permissions ORDER BY code",
                (rs, n) -> new PermissionView(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
    }

    public List<PermissionView> rolePermissions(String role) {
        return jdbc.query(
                "SELECT p.code,p.resource,p.action,p.description FROM permissions p JOIN role_permissions rp ON rp.permission_id=p.id JOIN roles r ON r.id=rp.role_id WHERE r.code=? ORDER BY p.code",
                (rs, n) -> new PermissionView(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                role);
    }

    public void setPermission(String role, String permission, boolean assigned, Instant now) {
        if (assigned)
            jdbc.update(
                    "INSERT INTO role_permissions(role_id,permission_id,granted_at) SELECT r.id,p.id,? FROM roles r CROSS JOIN permissions p WHERE r.code=? AND p.code=? ON CONFLICT DO NOTHING",
                    Timestamp.from(now),
                    role,
                    permission);
        else
            jdbc.update(
                    "DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code=?) AND permission_id=(SELECT id FROM permissions WHERE code=?)",
                    role,
                    permission);
    }

    public List<UUID> roleUsers(String role) {
        return jdbc.query(
                "SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code=? ORDER BY ur.user_id",
                (rs, n) -> rs.getObject(1, UUID.class),
                role);
    }

    public List<RoleView> roles() {
        return jdbc.query(
                "SELECT code,name FROM roles ORDER BY code", (rs, n) -> new RoleView(rs.getString(1), rs.getString(2)));
    }

    public long activeAdmins() {
        return Objects.requireNonNull(jdbc.queryForObject("""
            SELECT COUNT(DISTINCT u.id) FROM users u JOIN user_roles ur ON ur.user_id=u.id
            JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN' AND u.status='ACTIVE'
            AND EXISTS(SELECT 1 FROM accounts a JOIN account_identifiers i ON i.account_id=a.id
            WHERE a.user_id=u.id AND i.identifier_type='EMAIL' AND i.verified_at IS NOT NULL)
            """, Long.class));
    }

    public void setStatus(UUID user, String status, Instant now) {
        jdbc.update("UPDATE users SET status=?,updated_at=? WHERE id=?", status, Timestamp.from(now), user);
    }

    public void setRole(UUID user, String role, boolean assigned, Instant now) {
        if (assigned)
            jdbc.update(
                    "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,? FROM roles WHERE code=? ON CONFLICT DO NOTHING",
                    user,
                    Timestamp.from(now),
                    role);
        else
            jdbc.update(
                    "DELETE FROM user_roles WHERE user_id=? AND role_id IN (SELECT id FROM roles WHERE code=?)",
                    user,
                    role);
    }

    public void invalidate(UUID user, Instant now) {
        jdbc.update(
                "UPDATE users SET auth_version=auth_version+1,row_version=row_version+1,updated_at=? WHERE id=?",
                Timestamp.from(now),
                user);
        revokeAll(user);
        jdbc.update("UPDATE identity_action_tokens SET consumed=TRUE WHERE user_id=?", user);
    }

    public void audit(UUID actor, UUID target, String action, String reason, Instant now) {
        jdbc.update(
                "INSERT INTO identity_security_audit(id,actor_user_id,target_user_id,action,reason,occurred_at) VALUES (?,?,?,?,?,?)",
                ids.nextId(),
                actor,
                target,
                action,
                reason,
                Timestamp.from(now));
    }
}
