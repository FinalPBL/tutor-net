package com.tutornet.messaging.adapter.out.messaging;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import com.tutornet.messaging.platform.messaging.EventEnvelopeFactory;
import com.tutornet.messaging.platform.persistence.outbox.OutboxService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Drains Firestore dispatch records into the PostgreSQL outbox after a cross-store failure. */
@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class FirestoreDispatchRecovery {
    private static final Logger log = LoggerFactory.getLogger(FirestoreDispatchRecovery.class);
    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 5;

    private final ObjectProvider<FirebaseApp> firebase;
    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;
    private final Clock clock;
    private final String defaultTopic;

    public FirestoreDispatchRecovery(
            ObjectProvider<FirebaseApp> firebase,
            OutboxService outbox,
            EventEnvelopeFactory envelopes,
            Clock clock,
            @Value("${messaging.events-topic:messaging.events.v1}") String defaultTopic) {
        this.firebase = firebase;
        this.outbox = outbox;
        this.envelopes = envelopes;
        this.clock = clock;
        this.defaultTopic = defaultTopic;
    }

    @Scheduled(fixedDelayString = "${platform.messaging.outbox.firestore-recovery-interval:1000}")
    public void recover() {
        FirebaseApp app = firebase.getIfAvailable();
        if (app == null) return;
        try {
            Firestore db = FirestoreClient.getFirestore(app);
            recoverExpired(db);
            var snapshot = db.collectionGroup("dispatches")
                    .whereIn("status", List.of("PENDING", "FAILED"))
                    .limit(100)
                    .get()
                    .get(10, TimeUnit.SECONDS);
            for (DocumentSnapshot candidate : snapshot.getDocuments()) drain(db, candidate.getReference());
        } catch (Exception error) {
            log.warn(
                    "Firestore message dispatch recovery failed ({})",
                    error.getClass().getSimpleName());
        }
    }

    private void drain(Firestore db, DocumentReference reference) {
        UUID token = UUID.randomUUID();
        Instant now = clock.instant();
        Map<String, Object> dispatch = null;
        try {
            dispatch = db.runTransaction(tx -> {
                        DocumentSnapshot current = tx.get(reference).get();
                        if (!claimable(current, now)) return null;
                        Map<String, Object> update = new HashMap<>();
                        update.put("status", "PROCESSING");
                        update.put("claimToken", token.toString());
                        update.put("leaseUntil", timestamp(now.plus(LEASE)));
                        update.put("attempts", attempts(current) + 1);
                        tx.update(reference, update);
                        return new HashMap<>(current.getData());
                    })
                    .get(10, TimeUnit.SECONDS);
            if (dispatch == null) return;
            UUID eventId = UUID.fromString(string(dispatch, "eventId"));
            Map<String, Object> payload = payload(dispatch);
            outbox.enqueueIfAbsent(
                    string(dispatch, "topic", defaultTopic),
                    string(dispatch, "messageKey", string(dispatch, "conversationId")),
                    envelopes.create(
                            eventId,
                            string(dispatch, "eventType", "messaging.message.sent"),
                            integer(dispatch, "eventVersion", 1),
                            null,
                            payload));
            // OUTBOXED means PostgreSQL accepted the durable row; Kafka PUBLISHED remains owned by the PostgreSQL
            // outbox publisher and is only recorded after its acknowledgement.
            updateStatus(db, reference, token, "OUTBOXED", null);
        } catch (Exception error) {
            updateFailure(db, reference, token, dispatch, error);
        }
    }

    private void recoverExpired(Firestore db) throws Exception {
        Instant now = clock.instant();
        var snapshot = db.collectionGroup("dispatches")
                .whereEqualTo("status", "PROCESSING")
                .limit(100)
                .get()
                .get(10, TimeUnit.SECONDS);
        for (DocumentSnapshot candidate : snapshot.getDocuments()) {
            Timestamp leaseUntil = candidate.getTimestamp("leaseUntil");
            if (leaseUntil == null || !leaseUntil.toDate().toInstant().isBefore(now)) continue;
            db.runTransaction(tx -> {
                        DocumentSnapshot current =
                                tx.get(candidate.getReference()).get();
                        Timestamp currentLease = current.getTimestamp("leaseUntil");
                        if (!current.exists()
                                || !"PROCESSING".equals(current.getString("status"))
                                || currentLease == null
                                || !currentLease.toDate().toInstant().isBefore(now)) return null;
                        Map<String, Object> update = new HashMap<>();
                        // A lease can expire while PostgreSQL is unavailable. The handoff must remain
                        // recoverable; unlike a malformed dispatch, an abandoned claim has no durable
                        // evidence that the payload is permanently invalid.
                        update.put("status", "FAILED");
                        update.put("claimToken", null);
                        update.put("leaseUntil", null);
                        update.put("nextAttemptAt", timestamp(clock.instant()));
                        tx.update(candidate.getReference(), update);
                        return null;
                    })
                    .get(10, TimeUnit.SECONDS);
        }
    }

    private void updateStatus(Firestore db, DocumentReference reference, UUID token, String status, String error) {
        try {
            db.runTransaction(tx -> {
                        DocumentSnapshot current = tx.get(reference).get();
                        if (!claimedBy(current, token)) return null;
                        Map<String, Object> update = new HashMap<>();
                        update.put("status", status);
                        update.put("claimToken", null);
                        update.put("leaseUntil", null);
                        if (error == null) {
                            String completionField = successfulTimestampField(status);
                            if (completionField != null) update.put(completionField, timestamp(clock.instant()));
                        } else {
                            update.put("lastError", error);
                            int attempts = integer(current, "attempts", 1);
                            long seconds = 1L << Math.min(20, Math.max(0, attempts - 1));
                            update.put(
                                    "nextAttemptAt", timestamp(clock.instant().plusSeconds(seconds)));
                        }
                        tx.update(reference, update);
                        return null;
                    })
                    .get(10, TimeUnit.SECONDS);
        } catch (Exception markError) {
            log.warn(
                    "Could not update Firestore message dispatch ({})",
                    markError.getClass().getSimpleName());
        }
    }

    private void updateFailure(
            Firestore db, DocumentReference reference, UUID token, Map<String, Object> dispatch, Exception error) {
        try {
            if (dispatch == null) return;
            int attempt = integer(dispatch, "attempts", 0) + 1;
            boolean dead = failureStatus(error, attempt, integer(dispatch, "maxAttempts", MAX_ATTEMPTS))
                    .equals("DEAD");
            updateStatus(db, reference, token, dead ? "DEAD" : "FAILED", safeMessage(error));
        } catch (Exception ignored) {
            log.warn(
                    "Could not persist Firestore message dispatch failure ({})",
                    error.getClass().getSimpleName());
        }
    }

    private static boolean claimable(DocumentSnapshot snapshot, Instant now) {
        if (!snapshot.exists()) return false;
        String status = snapshot.getString("status");
        if (!"PENDING".equals(status) && !"FAILED".equals(status)) return false;
        Timestamp next = snapshot.getTimestamp("nextAttemptAt");
        return next == null || !next.toDate().toInstant().isAfter(now);
    }

    private static boolean claimedBy(DocumentSnapshot snapshot, UUID token) {
        return snapshot.exists()
                && "PROCESSING".equals(snapshot.getString("status"))
                && token.toString().equals(snapshot.getString("claimToken"));
    }

    private static int attempts(DocumentSnapshot snapshot) {
        return integer(snapshot, "attempts", 0);
    }

    private static int integer(DocumentSnapshot snapshot, String key, int fallback) {
        Long value = snapshot.getLong(key);
        return value == null ? fallback : Math.toIntExact(value);
    }

    private static int integer(Map<String, Object> data, String key, int fallback) {
        Object value = data.get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static String string(Map<String, Object> data, String key) {
        return string(data, key, null);
    }

    private static String string(Map<String, Object> data, String key, String fallback) {
        Object value = data.get(key);
        return value == null ? fallback : value.toString();
    }

    private static Map<String, Object> payload(Map<String, Object> data) {
        Map<String, Object> payload = new HashMap<>();
        for (String key : List.of("conversationId", "messageId", "senderUserId", "recipientUserId")) {
            payload.put(key, UUID.fromString(string(data, key)));
        }
        Object sentAt = data.get("sentAt");
        if (sentAt instanceof Timestamp timestamp)
            payload.put("sentAt", Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos()));
        return payload;
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }

    static String successfulTimestampField(String status) {
        return switch (status) {
            case "OUTBOXED" -> "outboxedAt";
            case "PUBLISHED" -> "publishedAt";
            default -> null;
        };
    }

    static String failureStatus(Throwable error, int attempt, int maxAttempts) {
        return isTransientHandoffFailure(error) || attempt < maxAttempts ? "FAILED" : "DEAD";
    }

    private static boolean isTransientHandoffFailure(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof DataAccessException || current instanceof java.sql.SQLException) return true;
            current = current.getCause();
        }
        return false;
    }

    private static String safeMessage(Throwable error) {
        return error.getClass().getSimpleName();
    }
}
