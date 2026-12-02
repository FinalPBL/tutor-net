package com.tutornet.messaging.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One chat message. {@code id} is chosen by the client so a retry of the same send is recognised, not duplicated.
 * The text is stored in Firestore only; events about the message never carry it.
 */
public record ChatMessage(UUID id, UUID conversationId, UUID senderUserId, String text, Instant sentAt) {

    /** Same limit as firebase/firestore.rules. */
    public static final int TEXT_MAX = 4000;

    public ChatMessage {
        if (id == null) throw DomainException.invalid("messageId", "messageId is required");
        if (text == null || text.isBlank()) throw DomainException.invalid("text", "text is required");
        if (text.length() > TEXT_MAX) {
            throw DomainException.invalid("text", "text must be at most " + TEXT_MAX + " characters");
        }
    }
}
