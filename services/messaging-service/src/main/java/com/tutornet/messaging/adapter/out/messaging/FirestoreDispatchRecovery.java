package com.tutornet.messaging.adapter.out.messaging;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.SetOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import com.tutornet.messaging.application.usecase.MessagingEventIdentity;
import com.tutornet.messaging.platform.messaging.EventEnvelopeFactory;
import com.tutornet.messaging.platform.persistence.outbox.OutboxService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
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

    static long firstMissingSequence(long highWaterMark, List<Long> dispatchedSequences) {
        if (highWaterMark < 1) return -1L;
        var present =
                dispatchedSequences == null ? java.util.Set.<Long>of() : java.util.Set.copyOf(dispatchedSequences);
        for (long sequence = 1; sequence <= highWaterMark; sequence++) {
            if (!present.contains(sequence)) return sequence;
        }
        return -1L;
    }

    static List<Long> orderedSequences(List<Long> sequences) {
        if (sequences == null) return List.of();
        return sequences.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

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
            recoverClientMessages(db);
            DocumentSnapshot dispatchCursor = null;
            while (true) {
                var dispatchQuery = db.collectionGroup("dispatches")
                        .whereIn("status", List.of("PENDING", "FAILED"))
                        .limit(100);
                if (dispatchCursor != null) dispatchQuery = dispatchQuery.startAfter(dispatchCursor);
                var snapshot = dispatchQuery.get().get(10, TimeUnit.SECONDS);
                for (DocumentSnapshot candidate : snapshot.getDocuments()) drain(db, candidate.getReference());
                if (snapshot.size() < 100) break;
                dispatchCursor = snapshot.getDocuments().get(snapshot.size() - 1);
            }
        } catch (Exception error) {
            log.warn(
                    "Firestore message dispatch recovery failed ({})",
                    error.getClass().getSimpleName());
        }
    }

    /**
     * Reconciles direct client writes, which intentionally cannot create dispatch documents under the Rules
     * allowlist. Checkpoints live outside conversation documents so clients cannot alter the handoff state.
     */
    private void recoverClientMessages(Firestore db) throws Exception {
        DocumentSnapshot cursor = null;
        while (true) {
            var query = db.collection("conversations")
                    .orderBy(FieldPath.documentId())
                    .limit(100);
            if (cursor != null) query = query.startAfter(cursor);
            QuerySnapshot rooms = query.get().get(10, TimeUnit.SECONDS);
            for (DocumentSnapshot room : rooms.getDocuments()) {
                try {
                    reconcileClientConversation(db, room);
                } catch (Exception error) {
                    // A malformed room/message must not abort the page sweep and starve later rooms. The
                    // conversation checkpoint is only advanced after a successful enqueue, so this room
                    // remains eligible for a later repair attempt.
                    log.warn(
                            "Firestore client-message reconciliation failed for one conversation ({})",
                            error.getClass().getSimpleName());
                }
            }
            if (rooms.size() < 100) break;
            cursor = rooms.getDocuments().get(rooms.size() - 1);
        }
    }

    private void reconcileClientConversation(Firestore db, DocumentSnapshot room) throws Exception {
        String conversationId = room.getId();
        DocumentReference checkpoint =
                db.collection("messageDispatchCheckpoints").document(conversationId);
        UUID leaseToken = UUID.randomUUID();
        Instant now = clock.instant();
        CheckpointLease lease = db.runTransaction(tx -> {
                    DocumentSnapshot current = tx.get(checkpoint).get();
                    Timestamp leaseUntil = current.getTimestamp("leaseUntil");
                    if (leaseUntil != null && !leaseUntil.toDate().toInstant().isBefore(now)) return null;
                    long last = current.getLong("lastDispatchedSequence") == null
                            ? 0L
                            : current.getLong("lastDispatchedSequence");
                    Map<String, Object> claim = new HashMap<>();
                    claim.put("lastDispatchedSequence", last);
                    claim.put("leaseToken", leaseToken.toString());
                    claim.put("leaseUntil", timestamp(now.plus(LEASE)));
                    tx.set(checkpoint, claim, SetOptions.merge());
                    return new CheckpointLease(last, leaseToken);
                })
                .get(10, TimeUnit.SECONDS);
        if (lease == null) return;
        try {
            Long highWater = room.getLong("conversationSequence");
            if (highWater == null || highWater < 1L) return;
            long next = lease.lastSequence() + 1L;
            while (next <= highWater) {
                QuerySnapshot messages = room.getReference()
                        .collection("messages")
                        .orderBy("sequence")
                        .startAt(next)
                        .limit(500)
                        .get()
                        .get(10, TimeUnit.SECONDS);
                Map<Long, DocumentSnapshot> ordered = new LinkedHashMap<>();
                messages.getDocuments().forEach(message -> {
                    Long sequence = message.getLong("sequence");
                    if (sequence != null && sequence > 0L && sequence <= highWater)
                        ordered.putIfAbsent(sequence, message);
                });
                long pageStart = next;
                while (next <= highWater) {
                    DocumentSnapshot message = ordered.get(next);
                    if (message == null) break; // Never skip a durable sequence gap.
                    DocumentReference dispatch =
                            room.getReference().collection("dispatches").document(message.getId());
                    DocumentSnapshot existing = dispatch.get().get(10, TimeUnit.SECONDS);
                    if (existing.exists()) {
                        String status = existing.getString("status");
                        if (!"OUTBOXED".equals(status) && !"PUBLISHED".equals(status)) break;
                    } else {
                        enqueueClientMessage(room, message);
                    }
                    advanceCheckpoint(db, checkpoint, leaseToken, next);
                    next++;
                }
                if (next > highWater || next == pageStart) break;
                boolean gapInPage = false;
                for (Long sequence : ordered.keySet()) {
                    if (sequence > next) {
                        gapInPage = true;
                        break;
                    }
                }
                if (gapInPage || messages.size() < 500) break;
            }
        } finally {
            releaseCheckpoint(db, checkpoint, leaseToken);
        }
    }

    private void enqueueClientMessage(DocumentSnapshot room, DocumentSnapshot message) {
        UUID conversationId = UUID.fromString(room.getId());
        UUID messageId = UUID.fromString(message.getId());
        UUID sender = UUID.fromString(message.getString("senderId"));
        Object membersValue = room.get("members");
        if (!(membersValue instanceof List<?> members)) throw new IllegalStateException("Conversation has no members");
        UUID recipient = members.stream()
                .map(Object::toString)
                .map(UUID::fromString)
                .filter(member -> !member.equals(sender))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Conversation has no recipient"));
        UUID eventId = MessagingEventIdentity.messageSentId(conversationId, messageId);
        Map<String, Object> payload = new HashMap<>();
        payload.put("conversationId", conversationId);
        payload.put("messageId", messageId);
        payload.put("senderUserId", sender);
        payload.put("recipientUserId", recipient);
        Timestamp sentAt = message.getTimestamp("sentAt");
        if (sentAt != null) payload.put("sentAt", Instant.ofEpochSecond(sentAt.getSeconds(), sentAt.getNanos()));
        Long sequence = message.getLong("sequence");
        if (sequence != null) payload.put("sequence", sequence);
        outbox.enqueueIfAbsent(
                defaultTopic,
                conversationId.toString(),
                envelopes.create(
                        eventId,
                        MessagingEventIdentity.MESSAGE_SENT_TYPE,
                        MessagingEventIdentity.MESSAGE_SENT_VERSION,
                        null,
                        payload));
        // The deterministic event ID makes retries idempotent. Outbox enqueue order is durable, but this
        // recovery path does not claim end-to-end Notification/Kafka ordering across multiple publishers.
    }

    private void advanceCheckpoint(Firestore db, DocumentReference checkpoint, UUID leaseToken, long sequence)
            throws Exception {
        Boolean advanced = db.runTransaction(tx -> {
                    DocumentSnapshot current = tx.get(checkpoint).get();
                    if (!current.exists() || !leaseToken.toString().equals(current.getString("leaseToken")))
                        return false;
                    Long last = current.getLong("lastDispatchedSequence");
                    long previous = last == null ? 0L : last;
                    if (sequence != previous + 1L) return false;
                    Map<String, Object> update = new HashMap<>();
                    update.put("lastDispatchedSequence", sequence);
                    update.put("leaseUntil", timestamp(clock.instant().plus(LEASE)));
                    tx.update(checkpoint, update);
                    return true;
                })
                .get(10, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(advanced)) throw new CheckpointAdvanceException();
    }

    private void releaseCheckpoint(Firestore db, DocumentReference checkpoint, UUID leaseToken) {
        try {
            db.runTransaction(tx -> {
                        DocumentSnapshot current = tx.get(checkpoint).get();
                        if (!current.exists() || !leaseToken.toString().equals(current.getString("leaseToken")))
                            return null;
                        Map<String, Object> release = new HashMap<>();
                        release.put("leaseToken", null);
                        release.put("leaseUntil", null);
                        tx.update(checkpoint, release);
                        return null;
                    })
                    .get(10, TimeUnit.SECONDS);
        } catch (Exception error) {
            log.warn(
                    "Could not release Firestore message checkpoint ({})",
                    error.getClass().getSimpleName());
        }
    }

    private record CheckpointLease(long lastSequence, UUID token) {}

    private static final class CheckpointAdvanceException extends Exception {}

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
        Object sequence = data.get("sequence");
        if (sequence instanceof Number number) payload.put("sequence", number.longValue());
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
