package com.tutornet.feed.adapter.in.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.feed.application.port.in.FeedEvent;
import com.tutornet.feed.application.port.in.FeedEventUseCasePort;
import com.tutornet.feed.platform.persistence.inbox.InboxService;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.kafka", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public class FeedEventConsumer {
    private static final String CONSUMER = "feed-service-projection-v1";
    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final FeedEventUseCasePort feedEvents;
    private final InboxService inbox;

    public FeedEventConsumer(ObjectMapper objectMapper, FeedEventUseCasePort feedEvents, InboxService inbox) {
        this.objectMapper = objectMapper;
        this.feedEvents = feedEvents;
        this.inbox = inbox;
    }

    @KafkaListener(
            id = "feed-social-content-projection",
            topics = "${feed.integration.social-content-topic}",
            groupId = "${spring.application.name}-projection")
    public void consumeSocialContent(String message) {
        consume(message);
    }

    @KafkaListener(
            id = "feed-marketplace-projection",
            topics = "${feed.integration.marketplace-topic}",
            groupId = "${spring.application.name}-projection")
    public void consumeMarketplace(String message) {
        consume(message);
    }

    @KafkaListener(
            id = "feed-social-graph-projection",
            topics = "${feed.integration.social-graph-topic}",
            groupId = "${spring.application.name}-projection")
    public void consumeSocialGraph(String message) {
        consume(message);
    }

    @KafkaListener(
            id = "feed-profile-projection",
            topics = "${feed.integration.profile-topic}",
            groupId = "${spring.application.name}-projection")
    public void consumeProfile(String message) {
        consume(message);
    }

    @KafkaListener(
            id = "feed-skill-projection",
            topics = "${feed.integration.skill-topic}",
            groupId = "${spring.application.name}-projection")
    public void consumeSkill(String message) {
        consume(message);
    }

    private void consume(String raw) {
        FeedEvent event = parse(raw);
        if (!feedEvents.supports(event.eventType())) return;
        inbox.executeOnce(CONSUMER, event.eventId(), () -> feedEvents.consume(event));
    }

    private FeedEvent parse(String raw) {
        try {
            JsonNode envelope = objectMapper.readTree(raw);
            JsonNode payloadNode = envelope.path("payload");
            if (payloadNode.isMissingNode() || !payloadNode.isObject()) {
                throw new IllegalArgumentException("Kafka event payload must be an object");
            }
            UUID eventId = UUID.fromString(requiredText(envelope, "eventId"));
            String eventType = requiredText(envelope, "eventType");
            int version = envelope.path("eventVersion").asInt(0);
            if (version < 1) throw new IllegalArgumentException("Kafka event is missing a valid eventVersion");
            Instant occurredAt = Instant.parse(requiredText(envelope, "occurredAt"));
            Map<String, Object> payload = objectMapper.convertValue(payloadNode, PAYLOAD_TYPE);
            return new FeedEvent(eventId, eventType, version, occurredAt, payload);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Kafka event is not valid JSON", ex);
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Kafka event is missing " + field);
        }
        return value.asText();
    }
}
