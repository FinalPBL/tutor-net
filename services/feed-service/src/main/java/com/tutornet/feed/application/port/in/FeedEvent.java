package com.tutornet.feed.application.port.in;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record FeedEvent(
        UUID eventId, String eventType, int eventVersion, Instant occurredAt, Map<String, Object> payload) {
    public FeedEvent {
        if (eventId == null || eventType == null || eventType.isBlank() || occurredAt == null || payload == null) {
            throw new IllegalArgumentException("eventId, eventType, occurredAt, and payload are required");
        }
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }
}
