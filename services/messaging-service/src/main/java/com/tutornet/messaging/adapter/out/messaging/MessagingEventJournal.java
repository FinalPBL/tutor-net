package com.tutornet.messaging.adapter.out.messaging;

import com.tutornet.messaging.application.port.out.MessagingEvents;
import com.tutornet.messaging.application.usecase.MessagingEventIdentity;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.platform.messaging.EventEnvelopeFactory;
import com.tutornet.messaging.platform.persistence.outbox.OutboxService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Writes a stable, idempotent message event to the local transactional outbox. */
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
        var payload = Map.of(
                "conversationId", conversation.id(),
                "messageId", message.id(),
                "senderUserId", message.senderUserId(),
                "recipientUserId", conversation.peerOf(message.senderUserId()),
                "sentAt", message.sentAt());
        outbox.enqueueIfAbsent(
                topic,
                conversation.id().toString(),
                factory.create(
                        MessagingEventIdentity.messageSentId(conversation, message),
                        MessagingEventIdentity.MESSAGE_SENT_TYPE,
                        MessagingEventIdentity.MESSAGE_SENT_VERSION,
                        null,
                        payload));
    }
}
