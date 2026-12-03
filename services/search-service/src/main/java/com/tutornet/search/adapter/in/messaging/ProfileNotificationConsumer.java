package com.tutornet.search.adapter.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.application.port.in.ProjectionOperations;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

public class ProfileNotificationConsumer {
    public static final String TOPIC = "profile.events.v1";

    private final ObjectMapper json;
    private final ProjectionOperations operations;

    public ProfileNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        this.json = json;
        this.operations = operations;
    }

    @KafkaListener(
            topics = TOPIC,
            groupId = "${search.kafka.profile-group-id:search-profile-refresh-v1}",
            containerFactory = "searchKafkaListenerFactory")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            if (record.value() == null || record.value().length() > 1_000_000)
                throw new IllegalArgumentException("Invalid event size");
            var event = json.readTree(record.value());
            UUID.fromString(event.path("eventId").asText());
            Instant.parse(event.path("occurredAt").asText());
            if ("profile.tutor.verification.decided"
                    .equals(event.path("eventType").asText())) return;
            if (!event.path("eventVersion").isIntegralNumber()
                    || !event.path("eventVersion").canConvertToInt()
                    || event.path("eventVersion").asInt() != 1
                    || !event.path("producer").asText().equals("profile-service")
                    || !Set.of("profile.changed", "profile.rate.changed")
                            .contains(event.path("eventType").asText()))
                throw new IllegalArgumentException("Invalid Profile event");
            UUID id = UUID.fromString(event.path("payload").path("userId").asText());
            if (!id.toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
            operations.refreshProfile(id);
        } catch (java.io.IOException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Invalid Profile event JSON", e);
        }
    }
}
