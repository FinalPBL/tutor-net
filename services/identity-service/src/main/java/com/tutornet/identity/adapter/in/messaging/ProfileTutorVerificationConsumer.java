package com.tutornet.identity.adapter.in.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.platform.persistence.inbox.InboxService;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;

/**
 * Become a Tutor: Profile owns the application and the admin review; Identity only turns the decision into the
 * TUTOR role. Other Profile events share the topic and are ignored. Each event is applied once through the inbox;
 * malformed events fail and reach the topic's DLT through the shared Kafka error handler.
 */
public class ProfileTutorVerificationConsumer {
    static final String EVENT_TYPE = "profile.tutor.verification.decided";
    static final String INBOX_CONSUMER = "identity-tutor-verification";
    private static final Logger log = LoggerFactory.getLogger(ProfileTutorVerificationConsumer.class);

    private final ObjectMapper json;
    private final InboxService inbox;
    private final AccountOperations accounts;
    private final String topic;

    public ProfileTutorVerificationConsumer(
            ObjectMapper json, InboxService inbox, AccountOperations accounts, String topic) {
        this.json = json;
        this.inbox = inbox;
        this.accounts = accounts;
        this.topic = topic;
    }

    @KafkaListener(
            topics = "${identity.tutor-verification.topic:profile.events.v1}",
            groupId = "${identity.tutor-verification.group-id:identity-tutor-verification-v1}")
    public void consume(ConsumerRecord<String, String> record) {
        JsonNode event = envelope(record);
        if (!EVENT_TYPE.equals(event.path("eventType").asText())) return;
        UUID eventId = UUID.fromString(event.path("eventId").asText());
        JsonNode payload = event.path("payload");
        UUID userId = uuid(payload, "userId");
        if (!userId.toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
        boolean verified =
                switch (payload.path("status").asText()) {
                    case "VERIFIED" -> true;
                    case "REJECTED" -> false;
                    default -> throw new IllegalArgumentException("Unsupported verification status");
                };
        UUID decidedBy = uuid(payload, "decidedBy");
        instant(payload.path("decidedAt"));
        boolean applied = inbox.executeOnce(INBOX_CONSUMER, eventId, () -> {
            var change = accounts.applyTutorVerification(userId, verified, decidedBy);
            log.info("Tutor verification event {} applied to user {}: {}", eventId, userId, change);
        });
        if (!applied) log.debug("Tutor verification event {} already applied", eventId);
    }

    private JsonNode envelope(ConsumerRecord<String, String> record) {
        if (!topic.equals(record.topic())
                || record.value() == null
                || record.value().length() > 64_000) throw new IllegalArgumentException("Invalid Profile event record");
        try {
            JsonNode event = json.readTree(record.value());
            UUID.fromString(event.path("eventId").asText());
            instant(event.path("occurredAt"));
            if (!event.path("eventVersion").isIntegralNumber()
                    || event.path("eventVersion").asInt() != 1
                    || !"profile-service".equals(event.path("producer").asText())
                    || !event.path("eventType").isTextual())
                throw new IllegalArgumentException("Invalid Profile event");
            return event;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid Profile event JSON", e);
        }
    }

    private static UUID uuid(JsonNode node, String field) {
        if (!node.path(field).isTextual()) throw new IllegalArgumentException(field + " required");
        return UUID.fromString(node.path(field).asText());
    }

    private static Instant instant(JsonNode value) {
        try {
            if (value.isTextual()) return Instant.parse(value.asText());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid timestamp", e);
        }
        throw new IllegalArgumentException("Timestamp required");
    }
}
