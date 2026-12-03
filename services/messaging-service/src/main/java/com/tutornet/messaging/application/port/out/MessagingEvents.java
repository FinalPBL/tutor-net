package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;

/** Integration events recorded in the service outbox. */
public interface MessagingEvents {

    /** Ensures one stable message event exists; payload contains identifiers only, never text. */
    void messageSent(Conversation conversation, ChatMessage message);
}
