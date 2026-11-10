package com.tutornet.identity.adapter.out.messaging;

import com.tutornet.identity.application.port.out.IdentityProvisioningEventPublisher;
import com.tutornet.identity.platform.messaging.EventEnvelopeFactory;
import com.tutornet.identity.platform.persistence.outbox.OutboxService;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Writes the Identity user-created event to the transactional outbox. */
@Component
@ConditionalOnProperty(name = "identity.provisioning.enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public final class OutboxIdentityUserCreatedEventPublisher implements IdentityProvisioningEventPublisher {
    static final String EVENT_TYPE = "identity.user.created";
    static final int EVENT_VERSION = 1;

    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;
    private final String topic;

    public OutboxIdentityUserCreatedEventPublisher(
            OutboxService outbox,
            EventEnvelopeFactory envelopes,
            @Value("${identity.provisioning.topic:identity.user-events.v1}") String topic) {
        this.outbox = outbox;
        this.envelopes = envelopes;
        this.topic = topic;
    }

    @Override
    public void publish(UUID userId, UUID causationId) {
        var payload = new IdentityUserCreatedPayload(userId);
        var event = envelopes.create(EVENT_TYPE, EVENT_VERSION, causationId, payload);
        outbox.enqueue(topic, userId.toString(), event);
    }
}
