package com.tutornet.socialcontent.platform.messaging;

import java.time.Instant;
import java.util.UUID;

public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String producer,
        String traceId,
        String correlationId,
        UUID causationId,
        T payload) {}
