package com.tutornet.scheduling.adapter.out.messaging;

import com.tutornet.scheduling.application.port.out.SchedulingEvents;
import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import com.tutornet.scheduling.platform.messaging.EventEnvelopeFactory;
import com.tutornet.scheduling.platform.persistence.outbox.OutboxService;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Writes durable events when the explicitly enabled platform outbox is available. */
@Component
public class OutboxSchedulingEvents implements SchedulingEvents {
    private final ObjectProvider<OutboxService> outbox;
    private final EventEnvelopeFactory envelopes;
    private final String topic;
    private static final String AVAILABILITY_SEARCH_TOPIC = "search.availability.v1";

    public OutboxSchedulingEvents(
            ObjectProvider<OutboxService> outbox,
            EventEnvelopeFactory envelopes,
            @Value("${scheduling.events-topic:scheduling.events.v1}") String topic) {
        this.outbox = outbox;
        this.envelopes = envelopes;
        this.topic = topic;
    }

    @Override
    public void availabilityPublished(Availability availability) {
        enqueue(
                "scheduling.availability.published.v1",
                availability.id().toString(),
                Map.of(
                        "availabilityId", availability.id(),
                        "tutorUserId", availability.tutorUserId(),
                        "startsAt", availability.startsAt(),
                        "endsAt", availability.endsAt(),
                        "timeZone", availability.timeZone().getId()));
    }

    @Override
    public void availabilitySnapshot(UUID tutorUserId, long revision, List<Availability> current) {
        var windows = current.stream()
                .map(a -> Map.of("start", a.startsAt(), "end", a.endsAt()))
                .toList();
        enqueue(
                AVAILABILITY_SEARCH_TOPIC,
                "search.availability.snapshot",
                tutorUserId.toString(),
                Map.of("id", tutorUserId, "revision", revision, "snapshot", Map.of("windows", windows)));
    }

    @Override
    public void sessionChanged(Session session) {
        enqueue(
                "scheduling.session." + session.status().name().toLowerCase() + ".v1",
                session.id().toString(),
                Map.of(
                        "sessionId", session.id(),
                        "relationshipId", session.relationshipId(),
                        "learnerUserId", session.learnerUserId(),
                        "tutorUserId", session.tutorUserId(),
                        "status", session.status().name(),
                        "startsAt", session.startsAt(),
                        "endsAt", session.endsAt()));
    }

    private void enqueue(String eventType, String key, Map<String, Object> payload) {
        enqueue(topic, eventType, key, payload);
    }

    private void enqueue(String targetTopic, String eventType, String key, Map<String, Object> payload) {
        OutboxService service = outbox.getIfAvailable();
        if (service != null) service.enqueue(targetTopic, key, envelopes.create(eventType, 1, null, payload));
    }
}
