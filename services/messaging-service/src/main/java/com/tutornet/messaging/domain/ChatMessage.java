package com.tutornet.messaging.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One chat message. {@code id} is chosen by the client (the Firestore document id), so a retried
 * write cannot duplicate it. The text is stored in Firestore only; events about the message never
 * carry it.
 */
public record ChatMessage(UUID id, UUID conversationId, UUID senderUserId, Instant sentAt) {

    public ChatMessage {
        if (id == null) throw DomainException.invalid("messageId", "messageId is required");
    }
}
