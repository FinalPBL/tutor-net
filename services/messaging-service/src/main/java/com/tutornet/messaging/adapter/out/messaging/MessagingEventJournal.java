package com.tutornet.messaging.adapter.out.messaging;

import com.tutornet.messaging.application.port.out.MessagingEvents;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.platform.messaging.EventEnvelopeFactory;
import com.tutornet.messaging.platform.persistence.outbox.OutboxService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Writes events to the outbox (same pattern as Marketplace's journal). Keyed by conversation id so the events of one
 * chat stay in order. Contract: contracts/events/messaging-service/. The message text is never included.
 */
@Component
public class MessagingEventJournal implements MessagingEvents {

    private final OutboxService outbox;
    private final EventEnvelopeFactory factory;
    private final String topic;

    public MessagingEventJournal(
            OutboxService outbox,
            EventEnvelopeFactory factory,
            @Value("${messaging.events-topic:messaging.events.v1}") String topic) {
        this.outbox = outbox;
        this.factory = factory;
        this.topic = topic;
    }

    @Override
    public void messageSent(Conversation conversation, ChatMessage message) {
        Map<String, Object> payload = Map.of(
                "conversationId", conversation.id(),
                "messageId", message.id(),
                "senderUserId", message.senderUserId(),
                "recipientUserId", conversation.peerOf(message.senderUserId()),
                "sentAt", message.sentAt());
        outbox.enqueue(topic, conversation.id().toString(), factory.create("messaging.message.sent", 1, null, payload));
    }
}
