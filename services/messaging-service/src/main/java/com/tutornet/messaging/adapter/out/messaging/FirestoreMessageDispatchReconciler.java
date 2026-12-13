package com.tutornet.messaging.adapter.out.messaging;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Pure decision logic for converting committed, sequenced Firestore messages into trusted dispatch candidates.
 * Persistence and outbox writes remain owned by {@link FirestoreDispatchRecovery}.
 */
public final class FirestoreMessageDispatchReconciler {

    public List<DispatchCandidate> reconcile(
            List<MessageRecord> messages, Set<String> existingDispatchMessageIds, long highWaterMark) {
        if (messages == null || existingDispatchMessageIds == null || highWaterMark < 1) return List.of();
        var bySequence = new HashMap<Long, MessageRecord>();
        for (MessageRecord message : messages) {
            if (message == null || message.sequence() < 1 || message.sequence() > highWaterMark) continue;
            bySequence.putIfAbsent(message.sequence(), message);
        }
        var dispatched = new HashSet<>(existingDispatchMessageIds);
        var result = new java.util.ArrayList<DispatchCandidate>();
        for (long sequence = 1; sequence <= highWaterMark; sequence++) {
            MessageRecord message = bySequence.get(sequence);
            if (message == null) break;
            if (dispatched.contains(message.messageId())) continue;
            result.add(new DispatchCandidate(
                    message.conversationId(),
                    message.messageId(),
                    sequence,
                    eventId(message.conversationId(), message.messageId())));
            dispatched.add(message.messageId());
        }
        return result.stream()
                .sorted(Comparator.comparingLong(DispatchCandidate::sequence))
                .toList();
    }

    String eventId(String conversationId, String messageId) {
        return UUID.nameUUIDFromBytes((conversationId + ":" + messageId).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    public record MessageRecord(String conversationId, String messageId, long sequence) {}

    public record DispatchCandidate(String conversationId, String messageId, long sequence, String eventId) {}
}
