package com.tutornet.profile.application.port.in.command;

import java.time.Instant;
import java.util.UUID;

public record ProvisionedEvent(
        UUID eventId,
        String eventType,
        Integer eventVersion,
        String producer,
        String traceId,
        Instant occurredAt,
        String correlationId,
        UUID causationId,
        Data payload) {
    public record Data(UUID userId, String fullName) {}

    public void validate(String key) {
        if (eventId == null
                || !"identity.user.provisioned".equals(eventType)
                || !Integer.valueOf(1).equals(eventVersion)
                || producer == null
                || producer.isBlank()
                || occurredAt == null
                || payload == null
                || payload.userId() == null
                || !payload.userId().toString().equals(key)
                || payload.fullName() == null
                || payload.fullName().isBlank()
                || payload.fullName().codePointCount(0, payload.fullName().length()) > 150)
            throw new InvalidEventException();
    }
}
