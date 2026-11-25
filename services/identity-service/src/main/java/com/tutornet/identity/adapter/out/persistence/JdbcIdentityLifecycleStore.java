package com.tutornet.identity.adapter.out.persistence;

import com.tutornet.identity.application.port.in.IdentityLifecycleOperations.LoginAccount;
import com.tutornet.identity.application.port.out.IdentityLifecycleStore;
import com.tutornet.identity.application.usecase.AccountFailure;
import com.tutornet.identity.platform.id.IdGenerator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

public final class JdbcIdentityLifecycleStore implements IdentityLifecycleStore {
    private final JdbcTemplate jdbc;
    private final IdGenerator ids;

    public JdbcIdentityLifecycleStore(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public boolean identifierExists(String type, String value) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM account_identifiers WHERE identifier_type=? AND identifier_normalized=?)",
                Boolean.class,
                type,
                value));
    }

    public void username(UUID account, String value, Instant now) {
        try {
            jdbc.update(
                    "INSERT INTO account_identifiers(id,account_id,identifier_type,identifier_value,identifier_normalized,verified_at,created_at,updated_at) VALUES (?,?,'USERNAME',?,?,?,?,?) ON CONFLICT (account_id,identifier_type) DO UPDATE SET identifier_value=EXCLUDED.identifier_value,identifier_normalized=EXCLUDED.identifier_normalized,updated_at=EXCLUDED.updated_at",
                    ids.nextId(),
                    account,
                    value,
                    value,
                    Timestamp.from(now),
                    Timestamp.from(now),
                    Timestamp.from(now));
        } catch (DuplicateKeyException e) {
            throw new AccountFailure(AccountFailure.Code.STATE_CONFLICT);
        }
    }

    public Optional<EmailChange> emailChange(UUID user) {
        return jdbc
                .query(
                        "SELECT * FROM identity_email_changes WHERE user_id=?",
                        (rs, n) -> new EmailChange(
                                rs.getString("email"),
                                rs.getString("token_hash"),
                                rs.getLong("auth_version"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getBoolean("consumed")),
                        user)
                .stream()
                .findFirst();
    }

    public void saveEmailChange(UUID user, EmailChange c) {
        jdbc.update(
                "INSERT INTO identity_email_changes(user_id,email,token_hash,auth_version,created_at,expires_at) VALUES (?,?,?,?,?,?) ON CONFLICT(user_id) DO UPDATE SET email=EXCLUDED.email,token_hash=EXCLUDED.token_hash,auth_version=EXCLUDED.auth_version,created_at=EXCLUDED.created_at,expires_at=EXCLUDED.expires_at,consumed=FALSE",
                user,
                c.email(),
                c.hash(),
                c.version(),
                Timestamp.from(c.createdAt()),
                Timestamp.from(c.expiresAt()));
    }

    public void changeEmail(UUID user, UUID account, String email, Instant now) {
        try {
            jdbc.update(
                    "UPDATE account_identifiers SET identifier_value=?,identifier_normalized=?,verified_at=?,updated_at=? WHERE account_id=? AND identifier_type='EMAIL'",
                    email,
                    email,
                    Timestamp.from(now),
                    Timestamp.from(now),
                    account);
        } catch (DuplicateKeyException e) {
            throw new AccountFailure(AccountFailure.Code.STATE_CONFLICT);
        }
        jdbc.update("UPDATE identity_email_changes SET consumed=TRUE WHERE user_id=?", user);
    }

    public List<LoginAccount> accounts(UUID user) {
        return jdbc.query(
                "SELECT a.id,a.provider,p.account_id IS NOT NULL AS has_password FROM accounts a LEFT JOIN password_credentials p ON p.account_id=a.id WHERE a.user_id=? ORDER BY a.provider",
                (rs, n) -> new LoginAccount(rs.getObject(1, UUID.class), rs.getString(2), rs.getBoolean(3)),
                user);
    }

    public Optional<UUID> googleUser(String subject) {
        return jdbc
                .query(
                        "SELECT user_id FROM accounts WHERE provider='GOOGLE' AND provider_subject=?",
                        (rs, n) -> rs.getObject(1, UUID.class),
                        subject)
                .stream()
                .findFirst();
    }

    public GoogleCreation createGoogle(String subject, String email, Instant now) {
        UUID user = ids.nextId(), account = ids.nextId();
        Timestamp at = Timestamp.from(now);
        jdbc.update("INSERT INTO users(id,status,created_at,updated_at) VALUES (?,'ACTIVE',?,?)", user, at, at);
        try {
            jdbc.update(
                    "INSERT INTO accounts(id,user_id,provider,provider_subject,created_at,updated_at) VALUES (?,?,'GOOGLE',?,?,?)",
                    account,
                    user,
                    subject,
                    at,
                    at);
            jdbc.update(
                    "INSERT INTO account_identifiers(id,account_id,identifier_type,identifier_value,identifier_normalized,verified_at,created_at,updated_at) VALUES (?,?,'EMAIL',?,?,?,?,?)",
                    ids.nextId(),
                    account,
                    email,
                    email,
                    at,
                    at,
                    at);
        } catch (DuplicateKeyException e) {
            throw new AccountFailure(AccountFailure.Code.STATE_CONFLICT);
        }
        jdbc.update(
                "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,? FROM roles WHERE code='LEARNER'",
                user,
                at);
        return new GoogleCreation(user, true);
    }

    public void linkGoogle(UUID user, String subject, Instant now) {
        try {
            jdbc.update(
                    "INSERT INTO accounts(id,user_id,provider,provider_subject,created_at,updated_at) VALUES (?,?,'GOOGLE',?,?,?)",
                    ids.nextId(),
                    user,
                    subject,
                    Timestamp.from(now),
                    Timestamp.from(now));
        } catch (DuplicateKeyException e) {
            throw new AccountFailure(AccountFailure.Code.STATE_CONFLICT);
        }
    }

    public void unlinkGoogle(UUID user) {
        jdbc.update("DELETE FROM accounts WHERE user_id=? AND provider='GOOGLE'", user);
    }
}
