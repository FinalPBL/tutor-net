package com.tutornet.skill.adapter.out.messaging;

import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.platform.messaging.EventEnvelopeFactory;
import com.tutornet.skill.platform.persistence.outbox.OutboxService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class SkillOutboxEventPublisher implements SkillEventPublisher {
    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;

    public SkillOutboxEventPublisher(OutboxService outbox, EventEnvelopeFactory envelopes) {
        this.outbox = outbox;
        this.envelopes = envelopes;
    }

    @Override
    public void publish(String eventType, String key, Map<String, Object> payload) {
        outbox.enqueue("skill.events", key, envelopes.create(eventType, 1, null, payload));
    }
}
