package com.tutornet.identity.adapter.out.persistence;

import com.tutornet.identity.adapter.out.mail.IdentityMailCipher;
import com.tutornet.identity.application.port.out.IdentityMail;
import com.tutornet.identity.application.port.out.IdentityMailQueue;
import com.tutornet.identity.platform.id.IdGenerator;
import java.io.*;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

public final class JdbcIdentityMailQueue implements IdentityMail, IdentityMailQueue {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(JdbcIdentityMailQueue.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final IdentityMailCipher cipher;
    private final IdGenerator ids;
    private final Clock clock;
    private final Map<String, Duration> lifetimes;

    public JdbcIdentityMailQueue(
            JdbcTemplate jdbc,
            TransactionTemplate tx,
            IdentityMailCipher cipher,
            IdGenerator ids,
            Clock clock,
            Map<String, Duration> lifetimes) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.cipher = cipher;
        this.ids = ids;
        this.clock = clock;
        this.lifetimes = Map.copyOf(lifetimes);
    }

    public void send(String email, String purpose, String token) {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Mail enqueue requires the business transaction");
        Duration ttl = lifetimes.get(purpose);
        if (ttl == null) throw new IllegalArgumentException("Unknown mail purpose");
        UUID id = ids.nextId();
        byte[] payload;
        try {
            var buffer = new ByteArrayOutputStream();
            var out = new DataOutputStream(buffer);
            out.writeUTF(email);
            out.writeUTF(purpose);
            out.writeUTF(token);
            payload = cipher.encrypt(id, buffer.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot encode identity mail");
        }
        Instant now = clock.instant();
        jdbc.update(
                "INSERT INTO identity_mail_deliveries(id,payload,expires_at,available_at,created_at) VALUES (?,?,?,?,?)",
                id,
                payload,
                Timestamp.from(now.plus(ttl)),
                Timestamp.from(now),
                Timestamp.from(now));
    }

    public Optional<Delivery> claim(Instant now) {
        // A row that cannot be decrypted (rotated key, corrupt payload) must not block the queue: before,
        // decoding failed inside the claim transaction, the claim rolled back and the same row came first
        // again on every run. Claim and decode are now separate; undecodable rows are dropped.
        for (int skipped = 0; skipped < 50; skipped++) {
            UUID claim = ids.nextId();
            Optional<Map.Entry<UUID, byte[]>> row = tx.execute(status -> jdbc
                    .query(
                            """
            UPDATE identity_mail_deliveries SET claim_id=?,lease_until=?,attempts=attempts+1
            WHERE id=(SELECT id FROM identity_mail_deliveries
              WHERE available_at<=? AND expires_at>? AND (lease_until IS NULL OR lease_until<=?)
              ORDER BY available_at,id LIMIT 1 FOR UPDATE SKIP LOCKED)
            RETURNING id,payload
            """,
                            (rs, n) -> Map.entry(rs.getObject("id", UUID.class), rs.getBytes("payload")),
                            claim,
                            Timestamp.from(now.plusSeconds(120)),
                            Timestamp.from(now),
                            Timestamp.from(now),
                            Timestamp.from(now))
                    .stream()
                    .findFirst());
            if (row.isEmpty()) return Optional.empty();
            UUID id = row.get().getKey();
            try {
                return Optional.of(decode(id, claim, row.get().getValue()));
            } catch (IllegalArgumentException | IllegalStateException e) {
                log.warn("Dropping undecodable identity mail delivery {}", id);
                tx.executeWithoutResult(
                        s -> jdbc.update("DELETE FROM identity_mail_deliveries WHERE id=? AND claim_id=?", id, claim));
            }
        }
        return Optional.empty();
    }

    private Delivery decode(UUID id, UUID claim, byte[] payload) {
        try {
            var in = new DataInputStream(new ByteArrayInputStream(cipher.decrypt(id, payload)));
            return new Delivery(id, claim, in.readUTF(), in.readUTF(), in.readUTF());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot decode identity mail");
        }
    }

    public void complete(Delivery d) {
        tx.executeWithoutResult(
                s -> jdbc.update("DELETE FROM identity_mail_deliveries WHERE id=? AND claim_id=?", d.id(), d.claim()));
    }

    public void retry(Delivery d, Instant now) {
        tx.executeWithoutResult(s -> jdbc.update("""
            UPDATE identity_mail_deliveries SET claim_id=NULL,lease_until=NULL,
              available_at=CAST(? AS timestamptz) + make_interval(secs => LEAST(300, 5 * power(2, LEAST(attempts,6)))::int)
            WHERE id=? AND claim_id=?
            """, Timestamp.from(now), d.id(), d.claim()));
    }

    public void purgeExpired(Instant now) {
        tx.executeWithoutResult(s -> jdbc.update("""
            DELETE FROM identity_mail_deliveries WHERE id IN
              (SELECT id FROM identity_mail_deliveries WHERE expires_at<=?
               AND (lease_until IS NULL OR lease_until<=?)
               ORDER BY expires_at LIMIT 500 FOR UPDATE SKIP LOCKED)
            """, Timestamp.from(now), Timestamp.from(now)));
    }
}
