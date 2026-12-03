package com.tutornet.messaging.platform.persistence.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.messaging.platform.messaging.EventEnvelope;
import java.time.Clock;
import java.util.Objects;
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
        enqueueIfAbsent(topic, key, event);
    }

    @Transactional
    public void enqueueIfAbsent(String topic, String key, EventEnvelope<?> event) {
        try {
            var existing = repository.findById(event.eventId());
            if (existing.isPresent()) {
                var row = existing.get();
                var stored = objectMapper.readTree(row.getPayload());
                var requestedPayload = objectMapper.valueToTree(event.payload());
                boolean metadataMatches = Objects.equals(row.getTopic(), topic)
                        && Objects.equals(row.getMessageKey(), key)
                        && Objects.equals(row.getEventType(), event.eventType())
                        && row.getEventVersion() == event.eventVersion();
                boolean payloadMatches = stored.path("payload").equals(requestedPayload);
                if (!metadataMatches || !payloadMatches) {
                    throw new IllegalStateException("Event ID already exists with different immutable event payload");
                }
                return;
            }
            repository.save(new OutboxEventJpaEntity(
                    event.eventId(),
                    topic,
                    key,
                    event.eventType(),
                    event.eventVersion(),
                    objectMapper.writeValueAsString(event),
                    clock.instant()));
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize outbox event", ex);
        }
    }
}
