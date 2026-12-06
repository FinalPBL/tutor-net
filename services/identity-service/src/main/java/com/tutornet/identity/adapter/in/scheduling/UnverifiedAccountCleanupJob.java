package com.tutornet.identity.adapter.in.scheduling;

import com.tutornet.identity.domain.UnverifiedAccountAge;
import com.tutornet.identity.platform.scheduling.JobRunner;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deletes self-registered accounts whose owner never proved the email before every verification or reset link
 * expired, freeing the address. The cutoff in {@link UnverifiedAccountAge} applies even when a link
 * is live, because anyone can request links for an unverified address. Accounts with audit history,
 * a linked provider or a pending email change are kept.
 */
public class UnverifiedAccountCleanupJob {
    private static final int BATCH = 500;
    private static final String CANDIDATES = """
            SELECT u.id FROM users u
            WHERE u.status='ACTIVE' AND u.created_at < ?
              AND (u.created_at < ? OR NOT EXISTS (SELECT 1 FROM identity_action_tokens t
                              WHERE t.user_id=u.id AND t.purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')
                                AND NOT t.consumed AND t.expires_at > ?))
              AND NOT EXISTS (SELECT 1 FROM accounts a WHERE a.user_id=u.id AND a.provider<>'LOCAL')
              AND NOT EXISTS (SELECT 1 FROM accounts a JOIN account_identifiers i ON i.account_id=a.id
                              WHERE a.user_id=u.id AND i.verified_at IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM identity_security_audit s WHERE u.id IN (s.actor_user_id, s.target_user_id))
              AND NOT EXISTS (SELECT 1 FROM identity_email_changes e WHERE e.user_id=u.id)
            ORDER BY u.created_at LIMIT ? FOR UPDATE OF u SKIP LOCKED
            """;
    private static final List<String> DELETES = List.of(
            "DELETE FROM identity_action_tokens WHERE user_id = ANY(?)",
            "DELETE FROM identity_refresh_tokens WHERE user_id = ANY(?)",
            "DELETE FROM user_roles WHERE user_id = ANY(?)",
            "DELETE FROM password_credentials WHERE account_id IN (SELECT id FROM accounts WHERE user_id = ANY(?))",
            "DELETE FROM account_identifiers WHERE account_id IN (SELECT id FROM accounts WHERE user_id = ANY(?))",
            "DELETE FROM accounts WHERE user_id = ANY(?)",
            "DELETE FROM users WHERE id = ANY(?)");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JobRunner runner;
    private final Duration verificationTtl;
    private final Clock clock;

    public UnverifiedAccountCleanupJob(
            JdbcTemplate jdbc, TransactionTemplate tx, JobRunner runner, Duration verificationTtl, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.runner = runner;
        this.verificationTtl = verificationTtl;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${identity.auth.unverified-cleanup-interval:1h}")
    public void run() {
        runner.run("identity-unverified-account-cleanup", this::purge);
    }

    /** Returns the number of deleted accounts. */
    public int purge() {
        int total = 0, deleted;
        do {
            deleted = tx.execute(s -> purgeBatch());
            total += deleted;
        } while (deleted == BATCH);
        return total;
    }

    private int purgeBatch() {
        var now = clock.instant();
        List<UUID> ids = jdbc.queryForList(
                CANDIDATES,
                UUID.class,
                Timestamp.from(now.minus(verificationTtl)),
                Timestamp.from(UnverifiedAccountAge.cutoff(now, verificationTtl)),
                Timestamp.from(now),
                BATCH);
        if (ids.isEmpty()) return 0;
        UUID[] array = ids.toArray(UUID[]::new);
        for (String sql : DELETES)
            jdbc.update(con -> {
                var ps = con.prepareStatement(sql);
                ps.setArray(1, con.createArrayOf("uuid", array));
                return ps;
            });
        return ids.size();
    }
}
