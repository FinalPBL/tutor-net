package com.tutornet.review.adapter.in.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.review.application.port.out.CompletedSessionProjection;
import com.tutornet.review.platform.persistence.inbox.InboxService;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperties({
    @ConditionalOnProperty(prefix = "platform.messaging.kafka", name = "enabled", havingValue = "true"),
    @ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
})
public class SchedulingSessionCompletedConsumer {
    private static final String CONSUMER = "review-service:scheduling-session-completed:v1";
    private final ObjectMapper json;
    private final CompletedSessionProjection projection;
    private final InboxService inbox;

    public SchedulingSessionCompletedConsumer(
            ObjectMapper json, CompletedSessionProjection projection, InboxService inbox) {
        this.json = json;
        this.projection = projection;
        this.inbox = inbox;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(
            UUID eventId,
            String eventType,
            Integer eventVersion,
            String occurredAt,
            String producer,
            Map<String, Object> payload) {}

    @KafkaListener(
            topics = "${review.scheduling-topic:scheduling.events.v1}",
            groupId = "${review.consumer-group:review-service}")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            Envelope event = json.readValue(record.value(), Envelope.class);
            validate(event);
            inbox.executeOnce(
                    CONSUMER,
                    event.eventId(),
                    () -> projection.recordCompletedSession(
                            uuid(event.payload(), "sessionId"), uuid(event.payload(), "relationshipId"),
                            uuid(event.payload(), "learnerUserId"), uuid(event.payload(), "tutorUserId"),
                            Instant.parse(event.occurredAt()), event.eventVersion()));
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid scheduling session completion event", e);
        }
    }

    private static void validate(Envelope e) {
        if (e == null
                || e.eventId() == null
                || !"scheduling.session.completed.v1".equals(e.eventType())
                || e.eventVersion() == null
                || e.eventVersion() != 1
                || !"scheduling-service".equals(e.producer())
                || e.payload() == null
                || !"COMPLETED".equals(e.payload().get("status"))) {
            throw new IllegalArgumentException("Unsupported scheduling event");
        }
        Instant.parse(e.occurredAt());
    }

    private static UUID uuid(Map<String, Object> payload, String name) {
        Object value = payload.get(name);
        if (!(value instanceof String text)) throw new IllegalArgumentException(name + " is required");
        return UUID.fromString(text);
    }
}
