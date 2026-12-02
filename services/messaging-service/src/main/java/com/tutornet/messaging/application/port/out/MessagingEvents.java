package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;

/** Integration events, recorded in the same transaction as the change they describe (outbox). */
public interface MessagingEvents {

    /** A new message reached the other member. Carries ids only, never the text. */
    void messageSent(Conversation conversation, ChatMessage message);
}
