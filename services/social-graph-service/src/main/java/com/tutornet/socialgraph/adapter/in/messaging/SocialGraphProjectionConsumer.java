package com.tutornet.socialgraph.adapter.in.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.platform.persistence.inbox.InboxService;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public class SocialGraphProjectionConsumer {
    private final ObjectMapper mapper;
    private final InboxService inbox;
    private final ApplySocialGraphProjectionPort projection;

    public SocialGraphProjectionConsumer(
            ObjectMapper mapper, InboxService inbox, ApplySocialGraphProjectionPort projection) {
        this.mapper = mapper;
        this.inbox = inbox;
        this.projection = projection;
    }

    @KafkaListener(topics = "${social-graph.events-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void consume(String rawEvent) throws Exception {
        JsonNode event = mapper.readTree(rawEvent);
        UUID eventId = UUID.fromString(requiredText(event, "eventId"));
        String eventType = requiredText(event, "eventType");
        if (!event.path("eventVersion").isIntegralNumber()
                || event.path("eventVersion").asInt() != 1) {
            throw new IllegalArgumentException("Unsupported Social Graph event version");
        }
        boolean follow =
                switch (eventType) {
                    case "social-graph.follow.created.v1", "social-graph.follow.deleted.v1" -> true;
                    case "social-graph.connection.created.v1", "social-graph.connection.deleted.v1" -> false;
                    default -> throw new IllegalArgumentException("Unsupported Social Graph event type: " + eventType);
                };
        JsonNode payload = event.path("payload");
        String firstField = follow ? "followerUserId" : "userAId";
        String secondField = follow ? "followedUserId" : "userBId";
        UUID first = UUID.fromString(requiredText(payload, firstField));
        UUID second = UUID.fromString(requiredText(payload, secondField));
        inbox.executeOnce(
                "social-graph-neo4j-projection-v1", eventId, () -> projection.apply(eventId, eventType, first, second));
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Social graph event is missing " + field);
        }
        return value.asText();
    }
}
