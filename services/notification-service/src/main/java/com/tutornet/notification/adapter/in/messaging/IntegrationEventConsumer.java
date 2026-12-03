package com.tutornet.notification.adapter.in.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.tutornet.notification.application.port.in.NotificationServicePort;
import com.tutornet.notification.domain.DomainException;
import com.tutornet.notification.domain.IncomingEvent;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes the events other services announce: marketplace.events.v1 (contracts/events/marketplace-service/) and
 * messaging.events.v1 (contracts/events/messaging-service/). Both use the same envelope; NotificationRules decides
 * what each event type means. Malformed events go straight to {topic}.DLT; database errors are retried with the
 * platform backoff first. Redeliveries are harmless: the notifications unique constraint drops duplicates.
 */
@Component
@ConditionalOnProperty(prefix = "platform.messaging.kafka", name = "enabled", havingValue = "true")
public class IntegrationEventConsumer {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(
            UUID eventId,
            String eventType,
            Integer eventVersion,
            String occurredAt,
            String producer,
            Map<String, Object> payload) {}

    static final class InvalidEventException extends RuntimeException {
        InvalidEventException(Throwable cause) {
            super("Invalid integration event", cause);
        }
    }

    private final ObjectMapper json;
    private final NotificationServicePort service;

    public IntegrationEventConsumer(
            ObjectMapper json, NotificationServicePort service, DefaultErrorHandler kafkaErrorHandler) {
        this.json = json;
        this.service = service;
        kafkaErrorHandler.addNotRetryableExceptions(InvalidEventException.class);
    }

    @KafkaListener(
            topics = {
                "${notification.marketplace-topic:marketplace.events.v1}",
                "${notification.messaging-topic:messaging.events.v1}"
            },
            groupId = "${notification.consumer-group:notification-service}")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            Envelope e = json.readValue(record.value(), Envelope.class);
            validateEnvelope(e);
            service.receive(new IncomingEvent(e.eventId(), e.eventType(), e.producer(), strings(e.payload())));
        } catch (DomainException | IllegalArgumentException | tools.jackson.core.JacksonException e) {
            throw new InvalidEventException(e);
        }
    }

    private static void validateEnvelope(Envelope event) {
        if (event == null
                || event.eventId() == null
                || event.eventType() == null
                || event.eventType().isBlank()) {
            throw new IllegalArgumentException("Event identity is required");
        }
        if (event.eventVersion() == null || event.eventVersion() != 1) {
            throw new IllegalArgumentException("Unsupported event version");
        }
        if (event.producer() == null || event.producer().isBlank()) {
            throw new IllegalArgumentException("Event producer is required");
        }
        try {
            Instant.parse(event.occurredAt());
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Event occurredAt must be an ISO-8601 instant", error);
        }
        String expectedProducer =
                switch (event.eventType()) {
                    case "messaging.message.sent" -> "messaging-service";
                    case "marketplace.offer.created",
                            "marketplace.offer.accepted",
                            "marketplace.offer.rejected",
                            "marketplace.opportunity.cancelled" -> "marketplace-service";
                    default -> null;
                };
        if (expectedProducer != null && !expectedProducer.equals(event.producer())) {
            throw new IllegalArgumentException("Event producer does not match event type");
        }
        if (event.eventType().startsWith("messaging.") && event.payload() == null) {
            throw new IllegalArgumentException("Message event payload is required");
        }
        if ("messaging.message.sent".equals(event.eventType())) {
            for (String field : new String[] {"conversationId", "messageId", "senderUserId", "recipientUserId"}) {
                requireUuid(event.payload(), field);
            }
            Object sentAt = event.payload().get("sentAt");
            if (!(sentAt instanceof String value)) {
                throw new IllegalArgumentException("Message sentAt is required");
            }
            try {
                Instant.parse(value);
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Message sentAt must be an ISO-8601 instant", error);
            }
        }
    }

    private static void requireUuid(Map<String, Object> payload, String field) {
        Object value = payload.get(field);
        if (!(value instanceof String text)) throw new IllegalArgumentException(field + " is required");
        try {
            UUID.fromString(text);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException(field + " must be a UUID", error);
        }
    }

    private static Map<String, String> strings(Map<String, Object> payload) {
        Map<String, String> out = new HashMap<>();
        if (payload != null)
            payload.forEach((k, v) -> {
                if (v != null) out.put(k, v.toString());
            });
        return out;
    }
}
