package com.tutornet.search.adapter.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.application.port.in.ProjectionOperations;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

/** Skill's existing events are invalidations, not versioned Search snapshots. */
public class SkillNotificationConsumer {
    public static final String TOPIC = "skill.events";

    private final ObjectMapper json;
    private final ProjectionOperations operations;

    public SkillNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        this.json = json;
        this.operations = operations;
    }

    @KafkaListener(
            topics = TOPIC,
            groupId = "${search.kafka.skill-group-id:search-skill-refresh-v1}",
            containerFactory = "searchKafkaListenerFactory")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            if (record.value() == null || record.value().length() > 1_000_000)
                throw new IllegalArgumentException("Invalid event size");
            var event = json.readTree(record.value());
            UUID.fromString(event.path("eventId").asText());
            Instant.parse(event.path("occurredAt").asText());
            if (!record.topic().equals("skill.events")
                    || !event.path("eventVersion").isIntegralNumber()
                    || !event.path("eventVersion").canConvertToInt()
                    || event.path("eventVersion").asInt() != 1
                    || !event.path("producer").asText().equals("skill-service")
                    || !event.path("eventType").isTextual()) throw new IllegalArgumentException("Invalid Skill event");
            // Catalog events share the topic; they do not carry tutorUserId.
            if (!Set.of("skill.tutor.capability.updated", "skill.tutor.skills.updated")
                    .contains(event.path("eventType").asText())) return;
            UUID id = UUID.fromString(event.path("payload").path("tutorUserId").asText());
            if (!id.toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
            operations.refreshSkills(id);
        } catch (java.io.IOException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Invalid Skill event JSON", e);
        }
    }
}
