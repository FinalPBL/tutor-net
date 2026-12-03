package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import java.util.Optional;
import java.util.UUID;

// Where messages live. The service creates rooms, signs clients in and reads messages back to
// announce them; clients write and read messages, guarded by firebase/firestore.rules.
public interface ChatStorePort {

    /** Creates or refreshes the room and its member list. Idempotent. */
    void ensureRoom(Conversation conversation);

    String signInToken(UUID userId);

    // The message the client wrote to conversations/{conversationId}/messages/{messageId}, if it
    // exists.
    Optional<ChatMessage> findMessage(UUID conversationId, UUID messageId);
}
