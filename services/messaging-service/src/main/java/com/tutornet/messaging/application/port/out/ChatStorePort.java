package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import java.util.UUID;

/**
 * Where messages live (Firestore, ADR 0002). Clients read messages directly, but all writes go through this service
 * so the message and its integration event have a durable retry path.
 */
public interface ChatStorePort {

    /** Creates or refreshes the room and its member list. Idempotent. */
    void ensureRoom(Conversation conversation);

    /**
     * Creates a message or returns the existing immutable message for an idempotent retry. Implementations must
     * reject reuse of an id with a different immutable payload.
     */
    MessageWrite addMessage(ChatMessage message);

    /**
     * Writes a message and its durable dispatch record in the same chat-store transaction when supported. The
     * default keeps test and non-dispatch stores source-compatible.
     */
    default MessageWrite addMessage(Conversation conversation, ChatMessage message) {
        return addMessage(message);
    }

    String signInToken(UUID userId);

    record MessageWrite(ChatMessage message, boolean created) {}
}
