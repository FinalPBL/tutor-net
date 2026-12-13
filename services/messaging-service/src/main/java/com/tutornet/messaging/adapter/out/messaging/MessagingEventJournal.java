package com.tutornet.messaging.adapter.out.messaging;

import com.tutornet.messaging.application.port.out.MessagingEvents;
import com.tutornet.messaging.application.usecase.MessagingEventIdentity;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.platform.messaging.EventEnvelopeFactory;
import com.tutornet.messaging.platform.persistence.outbox.OutboxService;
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
        var payload = new java.util.HashMap<String, Object>();
        payload.put("conversationId", conversation.id());
        payload.put("messageId", message.id());
        payload.put("senderUserId", message.senderUserId());
        payload.put("recipientUserId", conversation.peerOf(message.senderUserId()));
        payload.put("sentAt", message.sentAt());
        if (message.sequence() != null) payload.put("sequence", message.sequence());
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
