package com.tutornet.profile.application.port.in.command;

import java.time.Instant;
import java.util.UUID;

public record CreatedEvent(
        UUID eventId,
        String eventType,
        Integer eventVersion,
        String producer,
        String traceId,
        Instant occurredAt,
        String correlationId,
        UUID causationId,
        Data payload) {
    public record Data(UUID userId) {}

    public void validate(String key) {
        if (eventId == null
                || !"identity.user.created".equals(eventType)
                || !Integer.valueOf(1).equals(eventVersion)
                || !"identity-service".equals(producer)
                || occurredAt == null
                || payload == null
                || payload.userId() == null
                || !payload.userId().toString().equals(key)) throw new InvalidEventException();
    }
}
