package com.tutornet.feed.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record FeedProjection(
        FeedItemType itemType,
        UUID sourceId,
        UUID authorUserId,
        String sourceStatus,
        FeedVisibility visibility,
        Map<String, Object> payload,
        Long sourceVersion,
        Instant publishedAt,
        Instant sourceUpdatedAt) {
    public FeedProjection {
        Objects.requireNonNull(itemType, "itemType");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(authorUserId, "authorUserId");
        Objects.requireNonNull(visibility, "visibility");
        Objects.requireNonNull(publishedAt, "publishedAt");
        Objects.requireNonNull(payload, "payload");
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }
}
