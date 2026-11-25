package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.Conversation;
import java.util.UUID;

/**
 * Where messages live (Firestore, ADR 0002). The service only creates rooms and signs clients in; clients read
 * and write messages directly, guarded by firebase/firestore.rules.
 */
public interface ChatStorePort {

    /** Creates or refreshes the room and its member list. Idempotent. */
    void ensureRoom(Conversation conversation);

    String signInToken(UUID userId);
}
