package com.tutornet.notification.domain;

import java.util.Map;
import java.util.UUID;

/** The parts of an integration event envelope that decide who is notified and how. */
public record IncomingEvent(UUID eventId, String eventType, String producer, Map<String, String> payload) {

    public IncomingEvent {
        if (eventId == null) throw DomainException.invalid("eventId", "eventId is required");
        if (eventType == null || eventType.isBlank())
            throw DomainException.invalid("eventType", "eventType is required");
        if (producer == null || producer.isBlank()) throw DomainException.invalid("producer", "producer is required");
        payload = payload == null ? Map.of() : Map.copyOf(payload);
    }

    public UUID userId(String field) {
        try {
            return UUID.fromString(payload.get(field));
        } catch (RuntimeException e) {
            throw DomainException.invalid(field, field + " must be a UUID");
        }
    }
}
