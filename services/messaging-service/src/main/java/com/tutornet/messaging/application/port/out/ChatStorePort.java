package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import java.util.UUID;

/**
 * Where messages live (Firestore, ADR 0002). The service creates rooms, writes messages and signs clients in;
 * clients only read (live listeners), guarded by firebase/firestore.rules.
 */
public interface ChatStorePort {

    /** Creates or refreshes the room and its member list. Idempotent. */
    void ensureRoom(Conversation conversation);

    String signInToken(UUID userId);

    /**
     * Stores the message under conversations/{conversationId}/messages/{id}. Returns false when a message with
     * that id already exists (a retried send), in which case nothing is written.
     */
    boolean addMessage(ChatMessage message);
}
