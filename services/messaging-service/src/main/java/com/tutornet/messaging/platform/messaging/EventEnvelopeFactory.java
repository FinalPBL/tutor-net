package com.tutornet.messaging.platform.messaging;

import com.tutornet.messaging.platform.context.RequestContextHolder;
import com.tutornet.messaging.platform.id.IdGenerator;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EventEnvelopeFactory {
    private final IdGenerator ids;
    private final Clock clock;
    private final String serviceName;

    public EventEnvelopeFactory(IdGenerator ids, Clock clock, @Value("${spring.application.name}") String serviceName) {
        this.ids = ids;
        this.clock = clock;
        this.serviceName = serviceName;
    }

    public <T> EventEnvelope<T> create(String eventType, int eventVersion, UUID causationId, T payload) {
        return create(ids.nextId(), eventType, eventVersion, causationId, payload);
    }

    public <T> EventEnvelope<T> create(UUID eventId, String eventType, int eventVersion, UUID causationId, T payload) {
        var context = RequestContextHolder.current().orElse(null);
        return new EventEnvelope<>(
                eventId,
                eventType,
                eventVersion,
                clock.instant(),
                serviceName,
                context == null ? null : context.traceId(),
                context == null ? null : context.correlationId(),
                causationId,
                payload);
    }
}
