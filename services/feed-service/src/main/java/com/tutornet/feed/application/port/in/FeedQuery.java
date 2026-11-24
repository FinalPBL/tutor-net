package com.tutornet.feed.application.port.in;

import com.tutornet.feed.domain.FeedItemType;

public record FeedQuery(FeedItemType itemType, int limit, String cursor) {
    public FeedQuery {
        if (limit < 1 || limit > 50) throw new IllegalArgumentException("limit must be between 1 and 50");
        if (cursor != null && cursor.length() > 2048) throw new IllegalArgumentException("cursor is too long");
    }
}
