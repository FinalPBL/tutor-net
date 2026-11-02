package com.tutornet.socialcontent.platform.persistence.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialcontent.platform.messaging.EventEnvelope;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class OutboxService {
    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxService(OutboxEventRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public void enqueue(String topic, String key, EventEnvelope<?> event) {
        try {
            repository.save(new OutboxEventJpaEntity(
                    event.eventId(),
                    topic,
                    key,
                    event.eventType(),
                    event.eventVersion(),
                    objectMapper.writeValueAsString(event),
                    clock.instant()));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize outbox event", ex);
        }
    }
}
