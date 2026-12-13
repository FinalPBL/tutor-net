package com.tutornet.notification.adapter.out.persistence;

import com.tutornet.notification.application.port.out.PushDeliveryClaim;
import com.tutornet.notification.application.port.out.PushDeliveryQueuePort;
import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.platform.id.IdGenerator;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Persists service-owned push work independently of the optional Kafka outbox capability. */
@Repository
@ConditionalOnProperty(prefix = "firebase", name = "enabled", havingValue = "true")
public class JdbcPushDeliveryQueue implements PushDeliveryQueuePort {
    private static final TypeReference<Map<String, String>> DATA = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final IdGenerator ids;

    public JdbcPushDeliveryQueue(JdbcTemplate jdbc, ObjectMapper json, IdGenerator ids) {
        this.jdbc = jdbc;
        this.json = json;
        this.ids = ids;
    }

    @Override
    public void enqueue(Notification notification) {
        jdbc.update(
                """
                INSERT INTO notification_push_deliveries(notification_id,status,attempts,max_attempts,
                    next_attempt_at,created_at,updated_at)
                VALUES (?,'PENDING',0,5,?,?,?) ON CONFLICT (notification_id) DO NOTHING
                """,
                notification.id(),
                Timestamp.from(notification.createdAt()),
                Timestamp.from(notification.createdAt()),
                Timestamp.from(notification.createdAt()));
    }

    @Override
    @Transactional
    public Optional<PushDeliveryClaim> claimNext(Instant now, Duration lease) {
        if (now == null || lease == null || lease.isNegative() || lease.isZero()) return Optional.empty();

        jdbc.update("""
                UPDATE notification_push_deliveries
                SET status='DEAD', claim_token=NULL, lease_until=NULL, next_attempt_at=NULL,
                    last_error_code='LEASE_EXPIRED', updated_at=?
                WHERE status='PROCESSING' AND lease_until <= ? AND attempts >= max_attempts
                """, Timestamp.from(now), Timestamp.from(now));

        var claimToken = ids.nextId();
        Instant leaseUntil = now.plus(lease);
        List<PushDeliveryClaim> claims = jdbc.query(
                """
                WITH candidate AS (
                    SELECT d.notification_id
                    FROM notification_push_deliveries d
                    WHERE ((d.status IN ('PENDING','RETRY') AND d.next_attempt_at <= ?)
                        OR (d.status='PROCESSING' AND d.lease_until <= ? AND d.attempts < d.max_attempts))
                    ORDER BY COALESCE(d.next_attempt_at,d.lease_until), d.created_at, d.notification_id
                    LIMIT 1 FOR UPDATE SKIP LOCKED
                ), claimed AS (
                    UPDATE notification_push_deliveries d
                    SET status='PROCESSING', attempts=d.attempts+1, claim_token=?, lease_until=?,
                        next_attempt_at=NULL, last_error_code=NULL, updated_at=?
                    FROM candidate c
                    WHERE d.notification_id=c.notification_id
                    RETURNING d.notification_id,d.claim_token,d.attempts,d.max_attempts
                )
                SELECT c.notification_id,c.claim_token,c.attempts,c.max_attempts,
                    n.recipient_user_id,n.notification_type,n.title,n.body,n.payload::text AS data_json,
                    n.source_service,n.source_event_type,n.source_event_id,n.read_at,n.created_at
                FROM claimed c JOIN notifications n ON n.id=c.notification_id
                """,
                (rs, row) -> mapClaim(rs),
                Timestamp.from(now),
                Timestamp.from(now),
                claimToken,
                Timestamp.from(leaseUntil),
                Timestamp.from(now));
        return claims.stream().findFirst();
    }

    @Override
    public boolean markAccepted(PushDeliveryClaim claim, Instant at) {
        return finish(claim, "ACCEPTED", null, at, true);
    }

    @Override
    public boolean markNoDevices(PushDeliveryClaim claim, Instant at) {
        return finish(claim, "NO_DEVICES", null, at, false);
    }

    @Override
    public boolean markSuppressed(PushDeliveryClaim claim, Instant at) {
        return finish(claim, "SUPPRESSED", null, at, false);
    }

    @Override
    public boolean markRetry(PushDeliveryClaim claim, Instant retryAt, String failureCode, Instant at) {
        return jdbc.update(
                        """
                UPDATE notification_push_deliveries
                SET status='RETRY', next_attempt_at=?, claim_token=NULL, lease_until=NULL,
                    last_error_code=?, updated_at=?
                WHERE notification_id=? AND status='PROCESSING' AND claim_token=?
                """,
                        Timestamp.from(retryAt),
                        failureCode,
                        Timestamp.from(at),
                        claim.notificationId(),
                        claim.claimToken())
                == 1;
    }

    @Override
    public boolean markDead(PushDeliveryClaim claim, String failureCode, Instant at) {
        return finish(claim, "DEAD", failureCode, at, false);
    }

    private boolean finish(PushDeliveryClaim claim, String status, String failureCode, Instant at, boolean accepted) {
        return jdbc.update(
                        """
                UPDATE notification_push_deliveries
                SET status=?, claim_token=NULL, lease_until=NULL, next_attempt_at=NULL,
                    last_error_code=?, accepted_at=CAST(? AS TIMESTAMPTZ), updated_at=?
                WHERE notification_id=? AND status='PROCESSING' AND claim_token=?
                """,
                        status,
                        failureCode,
                        accepted ? Timestamp.from(at) : null,
                        Timestamp.from(at),
                        claim.notificationId(),
                        claim.claimToken())
                == 1;
    }

    private PushDeliveryClaim mapClaim(ResultSet rs) throws SQLException {
        Notification notification = new Notification(
                rs.getObject("notification_id", java.util.UUID.class),
                rs.getObject("recipient_user_id", java.util.UUID.class),
                Notification.Type.valueOf(rs.getString("notification_type")),
                rs.getString("title"),
                rs.getString("body"),
                json.readValue(rs.getString("data_json"), DATA),
                rs.getString("source_service"),
                rs.getString("source_event_type"),
                rs.getObject("source_event_id", java.util.UUID.class),
                instant(rs.getTimestamp("read_at")),
                instant(rs.getTimestamp("created_at")));
        return new PushDeliveryClaim(
                rs.getObject("notification_id", java.util.UUID.class),
                rs.getObject("claim_token", java.util.UUID.class),
                rs.getInt("attempts"),
                rs.getInt("max_attempts"),
                notification);
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
