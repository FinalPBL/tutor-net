package com.tutornet.search.adapter.in.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.ProjectionData;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

/**
 * Maps Marketplace's own opportunity events onto the Search opportunity fragment.
 *
 * <p>The owner payload has no area IDs, currency, time windows or source revision. Search leaves those empty rather
 * than inventing them: such opportunities match no area or price filter until Marketplace publishes the fields.
 */
public class MarketplaceNotificationConsumer {
    public static final String TOPIC = "marketplace.events.v1";
    private static final Set<String> SNAPSHOTS =
            Set.of("marketplace.opportunity.created", "marketplace.opportunity.updated");
    private static final String CANCELLED = "marketplace.opportunity.cancelled";
    /** Accepting an offer closes the opportunity; the owner emits no separate opportunity event for it. */
    private static final String ACCEPTED = "marketplace.offer.accepted";

    private final ObjectMapper json;
    private final ProjectionOperations operations;

    public MarketplaceNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        this.json = json;
        this.operations = operations;
    }

    @KafkaListener(
            topics = TOPIC,
            groupId = "${search.kafka.marketplace-group-id:search-marketplace-refresh-v1}",
            containerFactory = "searchKafkaListenerFactory")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            if (record.value() == null || record.value().length() > 1_000_000)
                throw new IllegalArgumentException("Invalid event size");
            var event = json.readTree(record.value());
            UUID.fromString(event.path("eventId").asText());
            // No source revision: occurredAt orders snapshots so a replayed older event cannot reopen a closed one.
            Instant occurredAt = Instant.parse(event.path("occurredAt").asText());
            if (!record.topic().equals(TOPIC)
                    || !event.path("eventVersion").isIntegralNumber()
                    || !event.path("eventVersion").canConvertToInt()
                    || event.path("eventVersion").asInt() != 1
                    || !event.path("producer").asText().equals("marketplace-service")
                    || !event.path("eventType").isTextual())
                throw new IllegalArgumentException("Invalid Marketplace event");
            String type = event.path("eventType").asText();
            // Other offer events share the topic and do not change what a learner's request looks like in Search.
            if (!SNAPSHOTS.contains(type) && !type.equals(CANCELLED) && !type.equals(ACCEPTED)) return;
            var payload = event.path("payload");
            UUID id = UUID.fromString(payload.path("opportunityId").asText());
            if (!id.toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
            operations.replaceOpportunity(
                    id,
                    occurredAt,
                    type.equals(CANCELLED)
                            ? ended("DELETED")
                            : type.equals(ACCEPTED) ? ended("CLOSED") : snapshot(payload));
        } catch (java.io.IOException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Invalid Marketplace event JSON", e);
        }
    }

    private static ProjectionData.Opportunity ended(String status) {
        return new ProjectionData.Opportunity(status, null, null, null, null, null, null, null, null, null);
    }

    private static ProjectionData.Opportunity snapshot(JsonNode p) {
        String status =
                switch (p.path("status").asText()) {
                    case "OPEN" -> "OPEN";
                    case "CLOSED" -> "CLOSED";
                    case "CANCELLED" -> "DELETED";
                    default -> throw new IllegalArgumentException("Unsupported opportunity status");
                };
        List<String> modes =
                switch (p.path("teachingMode").asText()) {
                    case "ONLINE" -> List.of("ONLINE");
                    case "OFFLINE" -> List.of("OFFLINE");
                    case "BOTH" -> List.of("ONLINE", "OFFLINE");
                    default -> throw new IllegalArgumentException("Unsupported teaching mode");
                };
        return new ProjectionData.Opportunity(
                status,
                p.path("title").isTextual() ? p.path("title").asText() : null,
                UUID.fromString(p.path("subjectId").asText()),
                p.path("gradeId").isTextual()
                        ? UUID.fromString(p.path("gradeId").asText())
                        : null,
                List.of(), // Owner sends province/district text, not Location area IDs.
                modes,
                null, // Owner sends no currency; a budget without one cannot be compared.
                List.of(), // Owner sends weekday preferences, not absolute windows.
                instant(p.path("createdAt")),
                null);
    }

    /** Accepts ISO-8601 text or epoch seconds, the two Jackson encodings of an Instant. */
    private static Instant instant(JsonNode value) {
        if (value.isTextual()) return Instant.parse(value.asText());
        if (value.isNumber()) {
            BigDecimal seconds = value.decimalValue();
            return Instant.ofEpochSecond(
                    seconds.longValue(),
                    seconds.remainder(BigDecimal.ONE).movePointRight(9).intValue());
        }
        throw new IllegalArgumentException("createdAt required");
    }
}
