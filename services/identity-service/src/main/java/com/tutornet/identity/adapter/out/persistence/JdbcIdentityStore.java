package com.tutornet.identity.adapter.out.persistence;

import com.tutornet.identity.application.port.out.IdentityStore;
import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.domain.*;
import com.tutornet.identity.platform.id.IdGenerator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;

/** Uses the same DataSource and transaction manager as the inherited JPA infrastructure. */
public final class JdbcIdentityStore implements IdentityStore {
    private final JdbcTemplate jdbc;
    private final IdGenerator ids;

    public JdbcIdentityStore(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    private void lockRegistrationEmail(String email) {
        jdbc.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", (PreparedStatementCallback<Void>) s -> {
            s.setString(1, email);
            s.execute();
            return null;
        });
    }

    @Override
    public boolean addRegistration(String email, String hash, Instant now, Instant expiresAt) {
        lockRegistrationEmail(email);
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM identity_pending_registrations WHERE email=? AND created_at>?)",
                Boolean.class,
                email,
                Timestamp.from(now.minusSeconds(60))))) return false;
        // Keep earlier links usable: an unauthenticated resend cannot cancel the owner's link.
        jdbc.update(
                "INSERT INTO identity_pending_registrations(token_hash,email,created_at,expires_at) VALUES (?,?,?,?)",
                hash,
                email,
                Timestamp.from(now),
                Timestamp.from(expiresAt));
        return true;
    }

    @Override
    public boolean registrationEligible(String email) {
        return !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM account_identifiers i JOIN accounts a ON a.id=i.account_id
                  JOIN users u ON u.id=a.user_id
                  WHERE i.identifier_type='EMAIL' AND i.identifier_normalized=? AND (
                    i.verified_at IS NOT NULL OR u.status<>'ACTIVE' OR a.provider<>'LOCAL'
                    OR EXISTS(SELECT 1 FROM accounts other WHERE other.user_id=u.id AND other.provider<>'LOCAL')
                    OR EXISTS(SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id
                              WHERE ur.user_id=u.id AND r.code<>'LEARNER')
                    OR EXISTS(SELECT 1 FROM identity_security_audit audit
                              WHERE u.id IN (audit.actor_user_id,audit.target_user_id))
                    OR EXISTS(SELECT 1 FROM identity_email_changes change WHERE change.user_id=u.id)))
                """, Boolean.class, email));
    }

    @Override
    public Optional<PendingRegistration> lockRegistration(String hash) {
        var emails = jdbc.queryForList(
                "SELECT email FROM identity_pending_registrations WHERE token_hash=?", String.class, hash);
        if (emails.isEmpty()) return Optional.empty();
        // Email before row/user locks, including when different valid tokens race for the same email.
        lockRegistrationEmail(emails.getFirst());
        return jdbc
                .query(
                        "SELECT email,expires_at,consumed FROM identity_pending_registrations WHERE token_hash=? FOR UPDATE",
                        (rs, n) -> new PendingRegistration(
                                rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getBoolean(3)),
                        hash)
                .stream()
                .findFirst();
    }

    @Override
    public void consumeRegistrations(String email) {
        jdbc.update("UPDATE identity_pending_registrations SET consumed=TRUE WHERE email=?", email);
    }

    @Override
    public RegistrationResult register(String email, String hash, Instant now) {
        // Serialize registrations for this normalized identifier inside the database transaction.
        lockRegistrationEmail(email);
        Optional<IdentityAccount> existing = lockByEmail(email);
        if (existing.isPresent())
            return new RegistrationResult(reclaimUnverified(existing.get(), email, hash, now), false);
        UUID user = ids.nextId(), account = ids.nextId();
        Timestamp at = Timestamp.from(now);
        jdbc.update("INSERT INTO users(id,status,created_at,updated_at) VALUES (?,'ACTIVE',?,?)", user, at, at);
        jdbc.update(
                "INSERT INTO accounts(id,user_id,provider,created_at,updated_at) VALUES (?,?,'LOCAL',?,?)",
                account,
                user,
                at,
                at);
        try {
            jdbc.update(
                    "INSERT INTO account_identifiers(id,account_id,identifier_type,identifier_value,identifier_normalized,created_at,updated_at) VALUES (?,?,'EMAIL',?,?,?,?)",
                    ids.nextId(),
                    account,
                    email,
                    email,
                    at,
                    at);
        } catch (DuplicateKeyException e) {
            throw new AuthFailure(AuthFailure.Code.EMAIL_EXISTS);
        }
        jdbc.update(
                "INSERT INTO password_credentials(account_id,password_hash,password_algorithm,password_changed_at,created_at,updated_at) VALUES (?,?,'BCRYPT',?,?,?)",
                account,
                hash,
                at,
                at,
                at);
        jdbc.update(
                "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,? FROM roles WHERE code='LEARNER'",
                user,
                at);
        return new RegistrationResult(
                new IdentityAccount(user, account, email, hash, false, "ACTIVE", 1, List.of("LEARNER")), true);
    }

    /**
     * Called only by token-proven completion, never by a public registration request.
     * Preserve legacy userId while replacing the untrusted credential with the owner's choice.
     */
    private IdentityAccount reclaimUnverified(IdentityAccount existing, String email, String hash, Instant now) {
        if (!registrationEligible(email)
                || existing.verified()
                || !existing.active()
                || existing.passwordHash() == null
                || !existing.email().equals(email)) throw new AuthFailure(AuthFailure.Code.EMAIL_EXISTS);
        resetPassword(existing.userId(), hash, now);
        jdbc.update(
                "DELETE FROM account_identifiers WHERE account_id=? AND identifier_type='USERNAME'",
                existing.accountId());
        return lockUser(existing.userId()).orElseThrow();
    }

    @Override
    public Optional<IdentityAccount> lockByEmail(String email) {
        List<UUID> users = jdbc.query(
                "SELECT a.user_id FROM account_identifiers i JOIN accounts a ON a.id=i.account_id WHERE i.identifier_type IN ('EMAIL','USERNAME') AND i.identifier_normalized=? ",
                (rs, n) -> rs.getObject(1, UUID.class),
                email);
        return users.stream()
                .findFirst()
                .flatMap(this::lockUser)
                .filter(account -> Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM account_identifiers i JOIN accounts a ON a.id=i.account_id WHERE a.user_id=? AND i.identifier_type IN ('EMAIL','USERNAME') AND i.identifier_normalized=?)",
                        Boolean.class,
                        account.userId(),
                        email)));
    }

    @Override
    public Optional<IdentityAccount> lockUser(UUID user) {
        // Every mutation locks the user first, avoiding races and inconsistent lock order across token types.
        if (jdbc.query("SELECT id FROM users WHERE id=? FOR UPDATE", (rs, n) -> rs.getObject(1, UUID.class), user)
                .isEmpty()) return Optional.empty();
        return findUser(user);
    }

    @Override
    public Optional<IdentityAccount> findUser(UUID user) {
        List<String> roles = jdbc.query(
                "SELECT r.code FROM roles r JOIN user_roles ur ON ur.role_id=r.id WHERE ur.user_id=? ORDER BY r.code",
                (rs, n) -> rs.getString(1),
                user);
        return jdbc
                .query(
                        """
            SELECT u.id,u.status,u.auth_version,a.id AS account_id,i.identifier_normalized,
                   i.verified_at,p.password_hash
            FROM users u JOIN accounts a ON a.user_id=u.id
            JOIN account_identifiers i ON i.account_id=a.id AND i.identifier_type='EMAIL'
            LEFT JOIN password_credentials p ON p.account_id=a.id WHERE u.id=? ORDER BY CASE WHEN a.provider='LOCAL' THEN 0 ELSE 1 END
            """,
                        (rs, n) -> new IdentityAccount(
                                user,
                                rs.getObject("account_id", UUID.class),
                                rs.getString("identifier_normalized"),
                                rs.getString("password_hash"),
                                rs.getTimestamp("verified_at") != null,
                                rs.getString("status"),
                                rs.getLong("auth_version"),
                                roles),
                        user)
                .stream()
                .findFirst();
    }

    @Override
    public int deleteExpiredTokens(Instant now, int batchSize) {
        int deleted = 0;
        // Keep consumed refresh tokens until absolute expiry: replay must still revoke the family.
        for (String table : List.of(
                "identity_refresh_tokens",
                "identity_action_tokens",
                "identity_email_changes",
                "identity_pending_registrations")) {
            String key = table.equals("identity_email_changes") ? "user_id" : "token_hash";
            deleted += jdbc.update(
                    "DELETE FROM " + table + " WHERE " + key + " IN (SELECT " + key + " FROM " + table
                            + " WHERE expires_at<=? ORDER BY expires_at LIMIT ? FOR UPDATE SKIP LOCKED)",
                    Timestamp.from(now),
                    batchSize);
        }
        return deleted;
    }

    @Override
    public void recordLogin(UUID user, String provider, Instant now) {
        jdbc.update(
                "UPDATE accounts SET last_login_at=?,updated_at=?,row_version=row_version+1 WHERE user_id=? AND provider=?",
                Timestamp.from(now),
                Timestamp.from(now),
                user,
                provider);
    }

    @Override
    public Optional<SessionToken> session(String hash) {
        return jdbc
                .query(
                        "SELECT * FROM identity_refresh_tokens WHERE token_hash=?",
                        (rs, n) -> new SessionToken(
                                hash,
                                rs.getObject("user_id", UUID.class),
                                rs.getObject("family_id", UUID.class),
                                rs.getLong("auth_version"),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getBoolean("consumed"),
                                rs.getBoolean("revoked")),
                        hash)
                .stream()
                .findFirst();
    }

    @Override
    public void addSession(SessionToken s, Instant now) {
        jdbc.update(
                "INSERT INTO identity_refresh_tokens(token_hash,user_id,family_id,auth_version,expires_at,created_at) VALUES (?,?,?,?,?,?)",
                s.hash(),
                s.userId(),
                s.familyId(),
                s.authVersion(),
                Timestamp.from(s.expiresAt()),
                Timestamp.from(now));
    }

    @Override
    public void consumeSession(String hash) {
        jdbc.update("UPDATE identity_refresh_tokens SET consumed=TRUE WHERE token_hash=?", hash);
    }

    @Override
    public void revokeFamily(UUID family) {
        jdbc.update("UPDATE identity_refresh_tokens SET revoked=TRUE WHERE family_id=?", family);
    }

    @Override
    public Optional<ActionToken> action(String hash) {
        return jdbc
                .query(
                        "SELECT * FROM identity_action_tokens WHERE token_hash=?",
                        (rs, n) -> new ActionToken(
                                hash,
                                rs.getObject("user_id", UUID.class),
                                rs.getString("purpose"),
                                rs.getLong("auth_version"),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getBoolean("consumed")),
                        hash)
                .stream()
                .findFirst();
    }

    @Override
    public boolean actionRecentlySent(UUID user, String purpose, Instant since) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM identity_action_tokens WHERE user_id=? AND purpose=? AND created_at>?)",
                Boolean.class,
                user,
                purpose,
                Timestamp.from(since)));
    }

    @Override
    public void addAction(ActionToken t, Instant now) {
        jdbc.update(
                "UPDATE identity_action_tokens SET consumed=TRUE WHERE user_id=? AND purpose=?",
                t.userId(),
                t.purpose());
        jdbc.update(
                "INSERT INTO identity_action_tokens(token_hash,user_id,purpose,auth_version,expires_at,created_at) VALUES (?,?,?,?,?,?)",
                t.hash(),
                t.userId(),
                t.purpose(),
                t.authVersion(),
                Timestamp.from(t.expiresAt()),
                Timestamp.from(now));
    }

    @Override
    public void consumeAction(String hash) {
        jdbc.update("UPDATE identity_action_tokens SET consumed=TRUE WHERE token_hash=?", hash);
    }

    @Override
    public void verifyEmail(UUID user, Instant now) {
        jdbc.update("UPDATE users SET row_version=row_version+1,updated_at=? WHERE id=?", Timestamp.from(now), user);
        jdbc.update(
                "UPDATE account_identifiers SET verified_at=?,updated_at=? WHERE identifier_type='EMAIL' AND account_id IN (SELECT id FROM accounts WHERE user_id=? AND provider='LOCAL')",
                Timestamp.from(now),
                Timestamp.from(now),
                user);
    }

    @Override
    public void resetPassword(UUID user, String hash, Instant now) {
        jdbc.update(
                "UPDATE password_credentials SET password_hash=?,password_changed_at=?,updated_at=?,row_version=row_version+1 WHERE account_id IN (SELECT id FROM accounts WHERE user_id=? AND provider='LOCAL')",
                hash,
                Timestamp.from(now),
                Timestamp.from(now),
                user);
        jdbc.update(
                "UPDATE users SET auth_version=auth_version+1,row_version=row_version+1,updated_at=? WHERE id=?",
                Timestamp.from(now),
                user);
        jdbc.update("UPDATE identity_refresh_tokens SET revoked=TRUE WHERE user_id=?", user);
        jdbc.update("UPDATE identity_action_tokens SET consumed=TRUE WHERE user_id=?", user);
    }

    @Override
    public boolean sessionActive(UUID user, UUID family, long version, Instant now) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM identity_refresh_tokens t JOIN users u ON u.id=t.user_id
              WHERE u.id=? AND u.status='ACTIVE' AND u.auth_version=? AND t.auth_version=u.auth_version
                AND t.family_id=? AND NOT t.revoked AND NOT t.consumed AND t.expires_at>?)
            """, Boolean.class, user, version, family, Timestamp.from(now)));
    }
}
