package com.tutornet.messaging.application.usecase;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Stable identity for a message event across Firestore recovery and the PostgreSQL outbox. */
public final class MessagingEventIdentity {
    public static final String MESSAGE_SENT_TYPE = "messaging.message.sent";
    public static final int MESSAGE_SENT_VERSION = 1;

    private MessagingEventIdentity() {}

    public static UUID messageSentId(Conversation conversation, ChatMessage message) {
        return UUID.nameUUIDFromBytes((conversation.id() + ":" + message.id()).getBytes(StandardCharsets.UTF_8));
    }
}
