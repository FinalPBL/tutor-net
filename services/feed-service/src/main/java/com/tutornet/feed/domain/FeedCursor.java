package com.tutornet.feed.domain;

import java.time.Instant;
import java.util.UUID;

public record FeedCursor(int followedBucket, Instant publishedAt, UUID itemId) {
    public FeedCursor {
        if (followedBucket != 0 && followedBucket != 1) {
            throw new IllegalArgumentException("followedBucket must be 0 or 1");
        }
        if (publishedAt == null || itemId == null) {
            throw new IllegalArgumentException("publishedAt and itemId are required");
        }
    }
}
