package com.tutornet.notification.adapter.in.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.tutornet.notification.application.port.in.NotificationServicePort;
import com.tutornet.notification.domain.DomainException;
import com.tutornet.notification.domain.IncomingEvent;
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
    record Envelope(UUID eventId, String eventType, String producer, Map<String, Object> payload) {}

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
            service.receive(new IncomingEvent(e.eventId(), e.eventType(), e.producer(), strings(e.payload())));
        } catch (DomainException | IllegalArgumentException | tools.jackson.core.JacksonException e) {
            throw new InvalidEventException(e);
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
