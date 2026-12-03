package com.tutornet.search.adapter.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.ProjectionData;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

/**
 * Review's {@code reputation.updated} carries the whole tutor summary, so Search stores it without reading the owner.
 * The topic is keyed by tutorUserId, so per-tutor order follows partition order. There is no source revision, so the
 * envelope's occurredAt orders summaries and keeps a replayed (for example DLT) event from restoring an older one.
 */
public class ReviewNotificationConsumer {
    public static final String TOPIC = "review.events.v1";

    private final ObjectMapper json;
    private final ProjectionOperations operations;

    public ReviewNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        this.json = json;
        this.operations = operations;
    }

    @KafkaListener(
            topics = TOPIC,
            groupId = "${search.kafka.review-group-id:search-review-refresh-v1}",
            containerFactory = "searchKafkaListenerFactory")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            if (record.value() == null || record.value().length() > 1_000_000)
                throw new IllegalArgumentException("Invalid event size");
            var event = json.readTree(record.value());
            UUID.fromString(event.path("eventId").asText());
            Instant occurredAt = Instant.parse(event.path("occurredAt").asText());
            if (!record.topic().equals(TOPIC)
                    || !event.path("eventVersion").isIntegralNumber()
                    || !event.path("eventVersion").canConvertToInt()
                    || event.path("eventVersion").asInt() != 1
                    || !event.path("producer").asText().equals("review-service")
                    || !event.path("eventType").isTextual()) throw new IllegalArgumentException("Invalid Review event");
            // review.created and review.visibility-changed are always followed by, or need, no index change.
            if (!event.path("eventType").asText().equals("reputation.updated")) return;
            var payload = event.path("payload");
            UUID tutor = UUID.fromString(payload.path("tutorUserId").asText());
            if (!tutor.toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
            if (!payload.path("reviewCount").isIntegralNumber()
                    || !payload.path("reviewCount").canConvertToLong())
                throw new IllegalArgumentException("reviewCount required");
            long count = payload.path("reviewCount").asLong();
            var rating = payload.path("averageRating");
            if (count > 0 && !rating.isNumber()) throw new IllegalArgumentException("averageRating required");
            // An empty summary may be sent as 0 or null; Search stores "no rating" as null.
            operations.replaceReputation(
                    tutor, occurredAt, new ProjectionData.Reputation(count == 0 ? null : rating.decimalValue(), count));
        } catch (java.io.IOException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Invalid Review event JSON", e);
        }
    }
}
