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
        jdbc.queryForObject("SELECT id FROM identity_admin_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    public Optional<UserDetails> user(UUID id) {
        return jdbc
                .query(
                        """
            SELECT u.id,u.status,u.row_version,i.identifier_normalized,i.verified_at
            FROM users u JOIN accounts a ON a.user_id=u.id AND a.provider='LOCAL'
            JOIN account_identifiers i ON i.account_id=a.id AND i.identifier_type='EMAIL' WHERE u.id=?
            """,
                        (rs, n) -> new UserDetails(
                                id,
                                rs.getString("identifier_normalized"),
                                rs.getString("status"),
                                rs.getTimestamp("verified_at") != null,
                                roleCodes(id),
                                rs.getLong("row_version")),
                        id)
                .stream()
                .findFirst();
    }

    private List<String> roleCodes(UUID id) {
        return jdbc.query(
                "SELECT r.code FROM roles r JOIN user_roles ur ON ur.role_id=r.id WHERE ur.user_id=? ORDER BY r.code",
                (rs, n) -> rs.getString(1),
                id);
    }

    public UserPage users(String email, int page, int size) {
        String filter = email == null ? "" : " AND i.identifier_normalized=?";
        String from =
                " FROM users u JOIN accounts a ON a.user_id=u.id AND a.provider='LOCAL' JOIN account_identifiers i ON i.account_id=a.id AND i.identifier_type='EMAIL' WHERE TRUE"
                        + filter;
        Object[] countArgs = email == null ? new Object[] {} : new Object[] {email};
        long total = Objects.requireNonNull(jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class, countArgs));
        Object[] args = email == null
                ? new Object[] {size, (long) page * size}
                : new Object[] {email, size, (long) page * size};
        List<UUID> found = jdbc.query(
                "SELECT u.id" + from + " ORDER BY u.created_at,u.id LIMIT ? OFFSET ?",
                (rs, n) -> rs.getObject(1, UUID.class),
                args);
        return new UserPage(found.stream().map(id -> user(id).orElseThrow()).toList(), page, size, total);
    }

    public List<SessionView> sessions(UUID user, UUID current, Instant now) {
        return jdbc.query(
                """
            SELECT family_id,MIN(created_at) created_at,MAX(created_at) last_used_at,MAX(expires_at) expires_at
            FROM identity_refresh_tokens WHERE user_id=? GROUP BY family_id
            HAVING BOOL_OR(NOT consumed AND NOT revoked AND expires_at>?)
            ORDER BY MIN(created_at),family_id
            """,
                (rs, n) -> new SessionView(
                        rs.getObject("family_id", UUID.class),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("last_used_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        current.equals(rs.getObject("family_id", UUID.class))),
                user,
                Timestamp.from(now));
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

    public List<RoleView> roles() {
        return jdbc.query(
                "SELECT code,name FROM roles ORDER BY code", (rs, n) -> new RoleView(rs.getString(1), rs.getString(2)));
    }

    public long activeAdmins() {
        return Objects.requireNonNull(jdbc.queryForObject("""
            SELECT COUNT(DISTINCT u.id) FROM users u JOIN user_roles ur ON ur.user_id=u.id
            JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN' AND u.status='ACTIVE'
            AND EXISTS(SELECT 1 FROM accounts a JOIN account_identifiers i ON i.account_id=a.id
            WHERE a.user_id=u.id AND a.provider='LOCAL' AND i.identifier_type='EMAIL' AND i.verified_at IS NOT NULL)
            """, Long.class));
    }

    public void setStatus(UUID user, String status, Instant now) {
        jdbc.update("UPDATE users SET status=?,updated_at=? WHERE id=?", status, Timestamp.from(now), user);
    }

    public void setRole(UUID user, String role, boolean assigned, Instant now) {
        if (assigned)
            jdbc.update(
                    "INSERT INTO user_roles(user_id,role_id,assigned_at) SELECT ?,id,? FROM roles WHERE code=? ON CONFLICT DO NOTHING",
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
