package com.tutornet.messaging.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A message stored in the conversation's Firestore subcollection.
 *
 * <p>The client chooses the id so a retry can be recognized. The text never leaves Firestore in an integration
 * event; Notification only needs the participant and message identifiers.
 */
public record ChatMessage(UUID id, UUID conversationId, UUID senderUserId, String text, Instant sentAt, Long sequence) {

    public static final int TEXT_MAX = 4000;

    public ChatMessage(UUID id, UUID conversationId, UUID senderUserId, String text, Instant sentAt) {
        this(id, conversationId, senderUserId, text, sentAt, null);
    }

    public ChatMessage {
        if (id == null) throw DomainException.invalid("messageId", "messageId is required");
        if (conversationId == null) throw DomainException.invalid("conversationId", "conversationId is required");
        if (senderUserId == null) throw DomainException.invalid("senderUserId", "senderUserId is required");
        if (text == null || text.isBlank()) throw DomainException.invalid("text", "text is required");
        if (text.length() > TEXT_MAX) {
            throw DomainException.invalid("text", "text must be at most " + TEXT_MAX + " characters");
        }
        if (sentAt == null) throw DomainException.invalid("sentAt", "sentAt is required");
    }
}
