package com.tutornet.messaging.application.port.in;

import com.tutornet.messaging.domain.Conversation;
import java.util.List;
import java.util.UUID;

public interface ConversationServicePort {

    /** Returns the pair's conversation, creating it if Marketplace says they may chat. */
    Opened open(UUID callerUserId, UUID peerUserId);

    List<Conversation> listMine(UUID callerUserId);

    /** A Firebase custom token so the client can read and write its conversations in Firestore. */
    String chatToken(UUID callerUserId);

    record Opened(Conversation conversation, boolean created) {}
}
